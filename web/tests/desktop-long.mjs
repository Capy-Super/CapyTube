// Plays videos in CapyTube Desktop past the first minutes and tells whether loading keeps up:
//   node tests/desktop-long.mjs <CapyTube.exe> [seconds] [video id...]
// The app must be built with an identifier of its own, as for desktop-perf.mjs. Fails when
// playback asks to try again, or does not reach the time asked for.
import { chromium } from '@playwright/test'
import { spawn } from 'node:child_process'

const [exe, limit = '150', ...ids] = process.argv.slice(2)
const CDP = Number(process.env.CAPY_CDP ?? 9334)
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const app = spawn(exe, [], { env: { ...process.env, WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS: `--remote-debugging-port=${CDP} --mute-audio` }, stdio: 'ignore' })
let failed = false
try {
  let browser
  for (let i = 0; i < 150 && !browser; i++) browser = await chromium.connectOverCDP(`http://127.0.0.1:${CDP}`).catch(() => sleep(100))
  let page
  while (!(page = browser.contexts().flatMap((c) => c.pages()).find((p) => /tauri\.localhost/.test(p.url())))) await sleep(50)
  page.on('console', (m) => !m.text().includes('Tracking Prevention') && console.log(`    ${m.type()}: ${m.text().slice(0, 300)}`))
  await sleep(4000)
  for (const id of ids.length ? ids : ['aqz-KE-bpKQ', 'dQw4w9WgXcQ']) {
    console.log(id)
    await page.evaluate((id) => { location.hash = `#/watch?v=${id}&t=0` }, id)
    let seen
    for (let s = 0; s <= Number(limit); s += 10) {
      await sleep(10_000)
      seen = await page.evaluate(() => { const v = document.querySelector('video'); return { t: +v.currentTime.toFixed(1), loaded: v.buffered.length ? +v.buffered.end(v.buffered.length - 1).toFixed(1) : 0, ready: v.readyState, paused: v.paused, h: v.videoHeight, retry: Boolean(document.querySelector('[data-retry]')) } })
      console.log(`  ${s + 10} s: ${JSON.stringify(seen)}`)
      if (seen.retry) break
    }
    if (seen.retry || seen.t < Number(limit) * 0.9) failed = true
  }
  // What the app noted, as "Copy diagnostics" in Settings gives it.
  await page.evaluate(() => { location.hash = '#/settings'; navigator.clipboard.writeText = async (text) => { window.copied = text } })
  await page.locator('button', { hasText: /diagnostics|chẩn đoán/i }).first().click({ timeout: 5000 })
  await sleep(1500)
  console.log(await page.evaluate(() => window.copied))
  await browser.close()
} finally {
  app.kill()
}
console.log(failed ? 'FAILED' : 'ok')
process.exit(failed ? 1 : 0)
