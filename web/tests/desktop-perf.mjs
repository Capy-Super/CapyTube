// Measures CapyTube Desktop as a person feels it, on a good network and on bad ones.
//   node tests/desktop-perf.mjs <CapyTube.exe> [good] [slow] [reset] [outage] [stall] [scroll] [glass]
// The app must be built with an identifier of its own (tauri build --no-bundle -c test.conf.json),
// so it never touches the real CapyTube's profile. Its video traffic goes through a small local
// proxy (HTTPS_PROXY) that can add delay, cut connections or go silent, for googlevideo only.
//   good   start, click to first frame, seek to playing
//   slow   the same with 200 ms added to every round trip
//   reset  every video connection cut, new ones refused for 6 s, while playing past the buffer
//   outage the same for 40 s: longer than any retry, so it must come back or offer to try again
//   stall  every video connection silent for 25 s
//   scroll frame times while Home scrolls
//   glass  video frames dropped while the controls lie on a playing video
import { chromium } from '@playwright/test'
import { spawn } from 'node:child_process'
import net from 'node:net'

const [exe, ...asked] = process.argv.slice(2)
const modes = asked.length ? asked : ['good']
const VIDEOS = ['aqz-KE-bpKQ', '9bZkp7q19f0', 'dQw4w9WgXcQ', 'M7lc1UVf-VE']
const CDP = Number(process.env.CAPY_CDP ?? 9334)
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const median = (list) => [...list].sort((a, b) => a - b)[Math.floor(list.length / 2)]

/** What the proxy does to googlevideo right now. */
const network = { delay: 0, refuse: false, silent: false }
const open = new Set()
let connections = 0
let requests = 0
const proxy = net.createServer((client) => {
  client.on('error', () => {})
  client.once('data', (head) => {
    const [, host, port] = /^CONNECT ([^:]+):(\d+)/.exec(head.toString('latin1')) ?? []
    if (!host) return client.destroy()
    const video = host.endsWith('googlevideo.com')
    if (video && network.refuse) return client.destroy()
    if (video) connections++
    const server = net.connect(Number(port), host)
    const close = () => { open.delete(close); client.destroy(); server.destroy() }
    if (video) open.add(close)
    for (const socket of [client, server]) { socket.on('error', close); socket.on('close', close) }
    const relay = (from, to) => from.on('data', async (chunk) => {
      const half = video ? network.delay / 2 : 0
      if (half) await sleep(half)
      while (video && network.silent && !to.destroyed) await sleep(200)
      if (!to.destroyed) to.write(chunk)
    })
    server.once('connect', async () => {
      if (video && network.delay) await sleep(network.delay)
      client.write('HTTP/1.1 200 OK\r\n\r\n')
      relay(client, server)
      relay(server, client)
    })
  })
})
await new Promise((r) => proxy.listen(0, '127.0.0.1', r))
const via = `http://127.0.0.1:${proxy.address().port}`

async function launch() {
  const from = performance.now()
  const app = spawn(exe, [], { env: { ...process.env, HTTPS_PROXY: via, WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS: `--remote-debugging-port=${CDP}` }, stdio: 'ignore' })
  let browser
  for (let i = 0; i < 100 && !browser; i++) browser = await chromium.connectOverCDP(`http://127.0.0.1:${CDP}`).catch(() => sleep(100))
  let page
  while (!(page = browser.contexts().flatMap((c) => c.pages()).find((p) => /tauri\.localhost/.test(p.url())))) await sleep(50)
  page.on('console', (m) => m.text().startsWith('CapyTube') && console.log(`    app: ${m.text().slice(0, 220)}`))
  page.on('request', (r) => { if (r.url().includes('ipc.localhost/net_open') && r.postData()?.includes('googlevideo.com')) requests++ })
  page.on('pageerror', (e) => console.log(`    page error: ${e.message.slice(0, 160)}`))
  await page.locator('main a[href^="#/watch"], main a[href^="#/shorts"]').first().waitFor({ timeout: 45_000 })
  await page.waitForFunction(() => !document.querySelector('[data-splash], .fixed.inset-0.z-50'), null, { timeout: 10_000 })
  return { app, browser, page, ms: performance.now() - from }
}

/** Opens a video from another page and waits for its first moving picture. */
const watch = (page, id, limit = 40_000) => page.evaluate(async ([id, limit]) => {
  location.hash = '#/settings'
  await new Promise((r) => setTimeout(r, 700))
  const from = performance.now()
  // t=0: from the start, not from where the last run left it, or the jumps land on loaded parts.
  location.hash = `#/watch?v=${id}&t=0`
  while (performance.now() - from < limit) {
    const v = document.querySelector('video')
    if (v && v.currentTime > 0.05 && v.readyState >= 3 && !v.paused) return Math.round(performance.now() - from)
    await new Promise((r) => setTimeout(r, 16))
  }
  return null
}, [id, limit])

/** Jumps to a part that is not loaded and waits until it plays from there. */
const seek = (page, part, limit = 40_000) => page.evaluate(async ([part, limit]) => {
  const v = document.querySelector('video')
  const to = v.duration * part
  const from = performance.now()
  v.currentTime = to
  while (performance.now() - from < limit) {
    if (v.currentTime > to + 0.1 && v.readyState >= 3) return Math.round(performance.now() - from)
    await new Promise((r) => setTimeout(r, 16))
  }
  return null
}, [part, limit])

const state = (page) => page.evaluate(() => { const v = document.querySelector('video'); return { t: +v.currentTime.toFixed(1), ready: v.readyState, h: v.videoHeight, retry: Boolean(document.querySelector('[data-retry]')) } })

const show = (label, list) => console.log(`  ${label}: median ${median(list.map((n) => n ?? Infinity))} ms  (${list.map((n) => n ?? 'never').join(', ')})`)

async function speed(page) {
  connections = requests = 0
  const starts = []
  const seeks = []
  for (const id of VIDEOS) {
    starts.push(await watch(page, id))
    await sleep(1500)
    for (const part of [0.6, 0.25]) seeks.push(await seek(page, part))
    console.log(`    ${id}: ${JSON.stringify(await state(page))}`)
  }
  show('click to picture', starts)
  show('seek to playing', seeks)
  console.log(`  video requests: ${requests}, connections opened: ${connections}`)
}

/** Breaks the network, jumps where nothing is loaded, and watches whether playback comes back. */
async function fault(page, begin, end, lasts) {
  await watch(page, VIDEOS[0])
  await sleep(3000)
  begin()
  const from = performance.now()
  setTimeout(end, lasts)
  const asked = page.locator('[data-retry]').waitFor({ timeout: 55_000 }).then(async () => {
    console.log(`  asked to try again after ${Math.round(performance.now() - from)} ms`)
    await sleep(Math.max(0, lasts + 500 - (performance.now() - from)))
    await page.locator('[data-retry]').click()
  }).catch(() => {})
  const back = await seek(page, 0.7, 60_000)
  void asked
  console.log(`  ${back === null ? 'NEVER came back' : `played again after ${Math.round(performance.now() - from)} ms`} (network was down ${lasts} ms) ${JSON.stringify(await state(page))}`)
}

const { app, browser, page, ms } = await launch()
try {
  console.log(`start to Home: ${Math.round(ms)} ms`)
  for (const mode of modes) {
    console.log(mode)
    if (mode === 'good') await speed(page)
    if (mode === 'slow') { network.delay = 200; await speed(page); network.delay = 0 }
    if (mode === 'reset') await fault(page, () => { network.refuse = true; open.forEach((close) => close()) }, () => { network.refuse = false }, 6000)
    if (mode === 'outage') await fault(page, () => { network.refuse = true; open.forEach((close) => close()) }, () => { network.refuse = false }, 40_000)
    if (mode === 'stall') await fault(page, () => { network.silent = true }, () => { network.silent = false }, 25_000)
    if (mode === 'glass') {
      await watch(page, VIDEOS[0])
      await sleep(5000)
      const box = await page.locator('video').boundingBox()
      const frames = () => page.evaluate(() => { const q = document.querySelector('video').getVideoPlaybackQuality(); return [q.droppedVideoFrames, q.totalVideoFrames] })
      // The built CSS once lost the blur while the development one had it.
      const frost = await page.locator('.glass-video').first().evaluate((el) => getComputedStyle(el).backdropFilter)
      if (!frost.includes('blur')) throw new Error(`the glass over the video is not frosted: ${frost}`)
      const from = await frames()
      for (let i = 0; i < 40; i++) { await page.mouse.move(box.x + 200 + i, box.y + 100); await sleep(200) }
      const to = await frames()
      console.log(`  dropped ${to[0] - from[0]} of ${to[1] - from[1]} frames ${JSON.stringify(await state(page))}`)
    }
    if (mode === 'scroll') {
      await page.evaluate(() => { location.hash = '#/' })
      await page.locator('main a[href^="#/watch"]').first().waitFor({ timeout: 45_000 })
      await sleep(1500)
      console.log('  ' + JSON.stringify(await page.evaluate(async () => {
        const frames = []
        let last = performance.now()
        const until = last + 6000
        while (last < until) {
          scrollBy(0, 24)
          const now = await new Promise(requestAnimationFrame)
          frames.push(now - last)
          last = now
        }
        frames.sort((a, b) => a - b)
        return { frames: frames.length, median: +frames[frames.length >> 1].toFixed(1), p95: +frames[Math.floor(frames.length * 0.95)].toFixed(1), over33: frames.filter((f) => f > 33).length, cards: document.querySelectorAll('main .card').length }
      })))
    }
  }
} finally {
  await browser.close().catch(() => {})
  app.kill()
  proxy.close()
  setTimeout(() => process.exit(), 500)
}
