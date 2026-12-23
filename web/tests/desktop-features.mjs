// Checks the new pages of CapyTube Desktop (needs `pnpm tauri dev` with the debug port, see desktop.mjs):
// glass search, watch page (player column stays while the list scrolls, comments, Mix queue),
// playlist, channel tabs, Shorts, settings. Screenshots go to CAPY_SHOTS or the temp folder.
import { chromium } from '@playwright/test'
import assert from 'node:assert/strict'
import path from 'node:path'
import os from 'node:os'

const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const browser = await chromium.connectOverCDP('http://127.0.0.1:9333')
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
const base = page.url().replace(/#.*$/, '')
const go = async (hash, wait = 2500) => { await page.goto(`${base}#${hash}`); await page.waitForTimeout(wait) }
const shot = async (name) => { await page.screenshot({ path: path.join(shots, `${name}.png`) }); console.log(`shot ${path.join(shots, name)}.png`) }

// No settings button in the top bar.
await go('/', 4000)
assert.equal(await page.locator('header a[href="#/settings"]').count(), 0, 'settings link in the top bar')

// Search opens over the blurred page.
await page.keyboard.press('/')
await page.waitForTimeout(500)
await page.keyboard.type('lofi')
await page.waitForTimeout(1500)
const veil = await page.locator('.search-veil').evaluate((el) => getComputedStyle(el).backdropFilter)
console.log('search veil', veil)
assert.match(veil, /blur/)
await shot('f-search')
await page.keyboard.press('Enter')
await page.waitForTimeout(3000)
console.log('search url', page.url().replace(base, ''))

// Watch from a Mix: queue, comments; the player column stays while the page scrolls.
await go('/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ', 9000)
await page.evaluate(() => { scrollTo(0, 0); document.querySelector('.quiet-scroll').scrollTop = 0 })
const before = await page.locator('video').boundingBox()
assert.ok(before.height > 300, 'player has no height')
const list = await page.locator('aside').first().boundingBox()
await page.mouse.move(list.x + list.width / 2, 600)
await page.mouse.wheel(0, 1500)
await page.waitForTimeout(800)
const after = await page.locator('video').boundingBox()
console.log('player top before/after scrolling the list', Math.round(before.y), Math.round(after.y), 'scrollY', await page.evaluate(() => scrollY))
assert.ok(Math.abs(before.y - after.y) < 2, 'player moved when the list scrolled')
// Theatre keeps the same player (no restart) and grows it smoothly.
const time = () => page.evaluate(() => document.querySelector('video').currentTime)
const t0 = await time()
await page.keyboard.press('t')
await page.waitForTimeout(150)
const mid = await page.locator('video').boundingBox()
await page.waitForTimeout(1200)
const big = await page.locator('video').boundingBox()
const t1 = await time()
console.log('theatre width', Math.round(after.width), '→ mid', Math.round(mid.width), '→', Math.round(big.width), '| time', t0.toFixed(1), '→', t1.toFixed(1))
assert.ok(big.width > after.width + 100, 'theatre did not grow the player')
assert.ok(t1 >= t0, 'theatre restarted the video')
await shot('f-watch-theatre')
await page.keyboard.press('t')
await page.waitForTimeout(1200)
console.log('queue rows', await page.locator('[aria-current]').count())
await shot('f-watch-mix')
await page.mouse.move(before.x + 200, before.y + before.height + 100)
await page.mouse.wheel(0, 900)
await page.waitForTimeout(3000)
console.log('comments', await page.locator('section[aria-label="Comments"] li, section[aria-label="Bình luận"] li').count())
await shot('f-watch-comments')

await go('/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI', 6000)
await shot('f-playlist')
await go('/channel/UCSJ4gkVC6NrvII8umztf0Ow', 5000)
await page.locator('main nav').getByRole('button', { name: /^(Shorts)$/ }).click()
await page.waitForTimeout(4000)
await shot('f-channel-shorts')
await go('/shorts', 10000)
const short = await page.locator('video').boundingBox()
// Shorts keep the side list; the Short sits in the middle of the page beside it.
assert.ok(await page.locator('nav[aria-label="CapyTube"]').isVisible(), 'side list hidden on Shorts')
const area = await page.locator('main').evaluate((m) => { const r = m.getBoundingClientRect(), s = getComputedStyle(m); return { left: r.left + parseFloat(s.paddingLeft), right: r.right - parseFloat(s.paddingRight) } })
const width = area.right + area.left
console.log('short centre vs page centre', Math.round(short.x + short.width / 2), Math.round(width / 2))
assert.ok(Math.abs(short.x + short.width / 2 - width / 2) < 12, 'Short is not centred')
const height = await page.evaluate(() => innerHeight)
console.log('short size', Math.round(short.width), Math.round(short.height), 'window height', height)
assert.ok(short.y + short.height <= height + 1 && short.height > short.width, 'Short does not fit the window')
await shot('f-shorts')
await go('/settings', 1500)
await shot('f-settings')
await go('/settings/capytube', 1500)
await shot('f-settings-capy')
await browser.close()
