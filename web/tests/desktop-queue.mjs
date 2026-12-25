// The queue and Watch later in CapyTube Desktop: node tests/desktop-queue.mjs <CapyTube.exe> [account]
// The app must be built with an identifier of its own, as for desktop-perf.mjs. With "account" it
// saves one video to the signed-in account's Watch later, finds it there, and takes it out again.
import { chromium } from '@playwright/test'
import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import os from 'node:os'
import path from 'node:path'

const [exe, account] = process.argv.slice(2)
const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))
const app = spawn(exe, [], { env: { ...process.env, WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS: '--remote-debugging-port=9334 --mute-audio' }, stdio: 'ignore' })
let code = 1
try {
  let browser
  for (let i = 0; i < 150 && !browser; i++) browser = await chromium.connectOverCDP('http://127.0.0.1:9334').catch(() => sleep(100))
  await sleep(4000)
  const page = browser.contexts().flatMap((c) => c.pages()).find((p) => /tauri\.localhost/.test(p.url()))
  page.setDefaultTimeout(20_000)
  page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
  const go = (hash) => page.evaluate((hash) => { location.hash = hash }, hash)
  const shot = (name) => page.screenshot({ path: path.join(shots, `${name}.png`) })
  const id = async (card) => /[?&]v=([\w-]+)/.exec(await card.locator('a[href*="/watch"]').first().getAttribute('href'))[1]
  const press = async (card, row) => {
    await card.scrollIntoViewIfNeeded()
    await card.hover()
    await card.locator('button[popovertarget]').click()
    await card.locator('[role=menuitem]').nth(row).click()
  }

  await go('#/watch?v=dQw4w9WgXcQ&t=0')
  const cards = page.locator('aside .group\\/card').filter({ has: page.locator('a[href*="/watch"]') })
  await cards.nth(3).waitFor()
  const ids = [await id(cards.nth(1)), await id(cards.nth(2))]
  await cards.nth(1).hover()
  await cards.nth(1).locator('button[popovertarget]').click()
  await sleep(400)
  await shot('queue-menu')
  await page.keyboard.press('Escape')
  await press(cards.nth(1), 0)
  await press(cards.nth(2), 0)
  await sleep(400)
  await shot('queue-panel')
  const panel = page.locator('aside section').first()
  assert.deepEqual(await panel.locator('li a').evaluateAll((all) => all.map((a) => /v=([\w-]+)/.exec(a.href)[1])), ids, 'both, in order')

  // To the end of the video: the first in the queue comes next and leaves the queue.
  await page.waitForFunction(() => document.querySelector('video').currentTime > 1)
  await page.evaluate(() => { const v = document.querySelector('video'); v.currentTime = v.duration - 1 })
  await page.waitForFunction((id) => location.hash.includes(id), ids[0], { timeout: 40_000 }).catch(async (e) => { await shot('queue-failed'); console.log(await page.evaluate(() => { const v = document.querySelector('video'); return JSON.stringify({ hash: location.hash, t: v.currentTime, of: v.duration, ended: v.ended, paused: v.paused, ready: v.readyState }) })); throw e })
  await sleep(1500)
  assert.equal(await panel.locator('li').count(), 1, 'the one playing left the queue')
  await panel.locator('li').first().hover()
  await panel.locator('li button').first().click()
  await sleep(300)
  assert.equal(await page.evaluate((id) => document.querySelector('aside section')?.textContent.includes(id) ?? false, ids[1]), false)
  console.log('queue ok')

  if (account) {
    const listed = async () => { await go('#/settings'); await sleep(500); await go('#/playlist?list=WL'); await sleep(5000); return page.locator('main a[href*="/watch"]').evaluateAll((all) => all.map((a) => /v=([\w-]+)/.exec(a.href)?.[1])) }
    const before = await listed()
    const video = ['jNQXAC9IVRw', 'aqz-KE-bpKQ'].find((id) => !before.includes(id))
    assert.ok(video, 'no video to try that is not saved already')
    await go(`#/watch?v=${video}&t=0`)
    const save = page.locator('button[aria-pressed]:has(svg)', { hasText: /^(Save|Saved|Lưu|Đã lưu)$/ })
    await save.waitFor()
    await sleep(3000)
    assert.equal(await save.getAttribute('aria-pressed'), 'false')
    await save.click()
    await sleep(2500)
    await shot('later-saved')
    const during = await listed()
    await shot('later-list')
    await go(`#/watch?v=${video}&t=0`)
    await save.waitFor()
    await sleep(1500)
    const shown = await save.getAttribute('aria-pressed')
    if (shown === 'true') await save.click()
    await sleep(2500)
    const after = await listed()
    console.log(`Watch later: ${before.length} before, there after saving ${during.includes(video)}, button shows it ${shown}, there after removing ${after.includes(video)}`)
    assert.ok(during.includes(video) && shown === 'true' && !after.includes(video))
  }
  code = 0
  await browser.close()
} finally {
  app.kill()
}
console.log(code ? 'FAILED' : 'ok')
process.exit(code)
