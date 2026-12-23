// Seek pictures, going on where a video was left, volume, media panel, Back to Home, and lists that
// survive a lost connection. Needs the app with a debug port:
//   CAPY_CDP=9333 node tests/desktop-watching.mjs [video] [home]
import { chromium } from '@playwright/test'
import assert from 'node:assert/strict'

const browser = await chromium.connectOverCDP(`http://127.0.0.1:${process.env.CAPY_CDP ?? 9333}`)
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
page.setDefaultTimeout(12_000)
const parts = process.argv.slice(2)
const part = (name) => !parts.length || parts.includes(name)
const wait = (ms) => page.waitForTimeout(ms)
const go = (hash) => page.evaluate((h) => { location.hash = h }, hash)
const until = (what, arg, timeout = 15_000) => page.waitForFunction(what, arg, { timeout })
const playing = () => until(() => { const v = document.querySelector('video'); return v && v.readyState >= 3 && !v.paused && v.currentTime > 0.1 })
const time = () => page.locator('video').evaluate((v) => v.currentTime)
const errors = []
page.on('pageerror', (e) => errors.push(e.message))
const BUNNY = 'aqz-KE-bpKQ'
const step = (name) => console.log('ok', name)

if (part('video')) {
// Seek pictures.
await go(`#/watch?v=${BUNNY}`)
await playing()
await page.locator('main h1').first().waitFor()
const video = await page.locator('video').boundingBox()
await page.mouse.move(video.x + 200, video.y + 100); await page.mouse.move(video.x + 210, video.y + 100)
const bar = await page.locator('[role=slider][aria-valuetext]').boundingBox()
await page.mouse.move(bar.x + bar.width / 2, bar.y + bar.height / 2)
const sheet = await page.locator('[data-seek-picture] > div').evaluate(async (el) => {
  const url = el.style.background.match(/url\("(.+?)"\)/)[1]
  const image = new Image(); image.src = url; await image.decode()
  return [image.naturalWidth, image.naturalHeight, el.getBoundingClientRect().width]
})
assert.deepEqual(sheet, [960, 540, 192])
step('seek pictures')

// Volume by key, kept for the next video.
await page.keyboard.press('ArrowDown'); await page.keyboard.press('ArrowDown')
const volume = await page.locator('video').evaluate((v) => v.volume)
assert.ok(volume < 1 && Math.abs(volume * 20 - Math.round(volume * 20)) < 1e-6, `volume ${volume}`)

// What Windows shows.
assert.match(await page.evaluate(() => navigator.mediaSession.metadata?.title ?? ''), /Bunny/)

// Left at a place, gone on from there, with a line on its card.
await page.mouse.click(bar.x + bar.width / 2, bar.y + bar.height / 2)
await until(() => document.querySelector('video').currentTime > 280)
await playing(); await wait(6500)
const leftAt = await time()
await go('#/watch?v=M7lc1UVf-VE')
await until(() => document.querySelector('video').currentTime < 200); await playing()
assert.equal(await page.locator('video').evaluate((v) => v.volume), volume, 'the volume changed with the video')
step('volume and media panel')
await go('#/library')
await page.locator(`main a[href*="${BUNNY}"] .thumb span span`).first().waitFor({ state: 'attached' })
await page.locator(`main a[href*="${BUNNY}"]`).first().click()
await playing()
const again = await time()
assert.ok(again > leftAt - 8 && again < leftAt + 12, `left at ${leftAt}, went on at ${again}`)
step('goes on where it was left')
await page.evaluate(() => { document.querySelector('video').volume = 1 })

}
if (part('home')) {
// Home: the same list in the same place after Back; new when Home is pressed.
await page.getByRole('link', { name: 'CapyTube' }).or(page.locator('a:has-text("CapyTube")')).first().click()
await until(() => document.querySelectorAll('main .lazy').length > 6)
for (let i = 0; i < 8; i++) { await page.mouse.move(700, 500); await page.mouse.wheel(0, 400); await wait(120) }
await wait(1500)
const seen = () => page.evaluate(() => { const card = document.elementsFromPoint(700, 500).find((e) => e.closest('main .lazy')); return { y: Math.round(scrollY), cards: document.querySelectorAll('main .lazy').length, at: card?.closest('.lazy').querySelector('h3')?.textContent } })
const before = await seen()
await page.locator('main .lazy a').nth(9).evaluate((a) => a.click())
await playing()
await page.locator('header button').first().click()
await until(() => document.querySelectorAll('main .lazy').length > 6); await wait(700)
const after = await seen()
assert.ok(after.cards >= before.cards && Math.abs(after.y - before.y) < 60, `Home moved: ${JSON.stringify([before, after])}`)
step(`Back keeps Home (at ${before.y}, now ${after.y})`)

// The next page fails: the list stays, and Try again works. Every call goes out through net_open.
const refused = { status: 200, headers: { 'Tauri-Response': 'error', 'Access-Control-Allow-Origin': '*', 'Access-Control-Expose-Headers': 'Tauri-Response' }, contentType: 'application/json', body: '"no connection (test)"' }
const noNetwork = (route) => (route.request().method() === 'OPTIONS' ? route.continue() : route.fulfill(refused))
await page.route('**/net_open', noNetwork)
await page.evaluate(() => scrollTo(0, document.documentElement.scrollHeight))
const row = page.locator('main [role=alert]')
await row.waitFor({ timeout: 20_000 })
const kept = (await seen()).cards
assert.ok(kept >= before.cards, 'the list went away')
await page.unroute('**/net_open', noNetwork)
await row.locator('button').click()
await until((n) => document.querySelectorAll('main .lazy').length > n, kept)
await page.route('**/net_open', noNetwork)
await go('#/channel/UCSJ4gkVC6NrvII8umztf0Ow')
const retry = page.locator('main .btn')
await retry.first().waitFor()
assert.equal(await page.locator('main .skeleton').count(), 0, 'a channel that cannot load waits for ever')
await page.unroute('**/net_open', noNetwork)
await retry.first().click()
await until(() => document.querySelectorAll('main .lazy').length > 4)
step('lists survive a lost connection')
}
assert.deepEqual(errors, [])
console.log('watching ok')
await browser.close()
