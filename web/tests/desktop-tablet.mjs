// CapyTube Desktop on Windows tablets: every page fits at common sizes, held either way, and works by touch.
// Needs the app with a debug port (see desktop.mjs): CAPY_CDP=9333 node tests/desktop-tablet.mjs
import { chromium } from '@playwright/test'
import assert from 'node:assert/strict'

const browser = await chromium.connectOverCDP(`http://127.0.0.1:${process.env.CAPY_CDP ?? 9333}`)
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
const cdp = await page.context().newCDPSession(page)
const wait = (ms) => page.waitForTimeout(ms)
const shot = async (name) => process.env.CAPY_SHOTS && page.screenshot({ path: `${process.env.CAPY_SHOTS}/${name}.png` })
const size = (width, height) => cdp.send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false })
const go = async (hash, ms = 3500) => { await page.evaluate((h) => { location.hash = h }, hash); await wait(ms) }
/** What sticks out of the window, or lies on something it should not. */
const outside = () => page.evaluate(() => {
  const list = [...document.querySelectorAll('header button, nav, main > * *')].filter((el) => {
    const r = el.getBoundingClientRect()
    if (!r.width || !r.height || r.bottom < 0 || r.top > innerHeight) return false
    for (let up = el; up && up !== document.body; up = up.parentElement) if (/auto|scroll|hidden|clip/.test(getComputedStyle(up).overflowX) || up.classList.contains('ambient')) return false
    return r.right > innerWidth + 1 || r.left < -1
  }).slice(0, 4).map((el) => `${el.tagName}.${String(el.className?.baseVal ?? el.className).slice(0, 50)}`)
  return { page: document.documentElement.scrollWidth - document.documentElement.clientWidth, list }
})
const PAGES = [['home', '/'], ['watch', '/watch?v=aqz-KE-bpKQ'], ['shorts', '/shorts'], ['channel', '/channel/UCSJ4gkVC6NrvII8umztf0Ow'], ['search', '/search?q=lofi'], ['playlist', '/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI'], ['subscriptions', '/subscriptions'], ['settings', '/settings'], ['settings-capy', '/settings/capytube']]
const SIZES = [[720, 1080], [853, 1280], [912, 1368], [1024, 768], [1280, 800], [1368, 912]]
let bad = 0
try {
  await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 })
  console.log('coarse', await page.evaluate(() => [matchMedia('(pointer: coarse)').matches, matchMedia('(any-pointer: coarse)').matches]))
  if (!process.env.CAPY_TOUCH_ONLY) for (const [name, hash] of PAGES) {
    await size(...SIZES[0]); await go(hash, name === 'shorts' || name === 'watch' ? 8000 : 5000)
    for (const [w, h] of SIZES) {
      await size(w, h); await wait(900)
      const found = await outside()
      if (found.page > 0 || found.list.length) { bad++; console.log(name, w, h, JSON.stringify(found)) }
      await shot(`${name}-${w}`)
    }
  }
  assert.equal(bad, 0, 'something does not fit')

  // By touch, held upright: the rail opens the whole list, which leaves when a place is picked.
  const touch = async (x, y) => { await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] }); await wait(40); await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] }) }
  const middle = async (locator) => { const b = await locator.boundingBox(); return [b.x + b.width / 2, b.y + b.height / 2] }
  await size(853, 1280); await go('/')
  const list = page.locator('nav[aria-label="CapyTube"]')
  assert.equal(await list.isVisible(), false, 'the whole list shows in a narrow window')
  await touch(...await middle(page.getByRole('button', { name: 'Menu' }))); await wait(500)
  assert.equal(await list.isVisible(), true, 'the list did not open'); await shot('list-open')
  await touch(...await middle(list.getByRole('link', { name: /^(Shorts)$/ }))); await wait(600)
  assert.ok(page.url().includes('/shorts') && !(await list.isVisible()), 'the list stayed open')

  // The player: a tap shows the controls and they stay; another hides them; two skip.
  await go('/watch?v=aqz-KE-bpKQ')
  await page.waitForFunction(() => document.querySelector('video')?.currentTime > 0.5, null, { timeout: 40_000 }); await wait(3200)
  const shown = () => page.locator('[role=slider][aria-valuetext]').evaluate((el) => getComputedStyle(el).visibility === 'visible')
  const state = () => page.locator('video').evaluate((v) => ({ paused: v.paused, at: v.currentTime }))
  const player = async (part) => { const b = await page.locator('video').boundingBox(); return [b.x + b.width * part, b.y + b.height * 0.35] }
  assert.equal(await shown(), false, 'controls still there')
  await touch(...await player(0.5)); await wait(900)
  assert.deepEqual([await shown(), (await state()).paused], [true, false], 'a tap must show the controls, and only that'); await shot('tap')
  await touch(...await player(0.5)); await wait(500)
  assert.deepEqual([await shown(), (await state()).paused], [false, false], 'a second tap must hide them')
  const before = (await state()).at
  await touch(...await player(0.85)); await wait(60); await touch(...await player(0.85)); await wait(900)
  assert.ok((await state()).at > before + 8, 'two taps on the right did not skip')
  // The settings panel, all by touch, in full screen.
  await page.bringToFront(); await wait(2800); await touch(...await player(0.5)); await wait(400)
  await touch(...await middle(page.locator('button[aria-label="Full screen"], button[aria-label="Toàn màn hình"]'))); await wait(1500)
  assert.ok(await page.evaluate(() => Boolean(document.fullscreenElement)), 'no full screen by touch')
  await touch(...await player(0.5)); await wait(300); if (!(await shown())) { await touch(...await player(0.5)); await wait(300) }
  await touch(...await middle(page.locator('.capy-video ~ div button[aria-expanded]'))); await wait(400)
  await touch(...await middle(page.getByRole('menuitem').first())); await wait(400)
  await touch(...await middle(page.getByRole('menuitemradio', { name: '1.5×' }))); await wait(400); await shot('full-touch')
  assert.equal(await page.locator('video').evaluate((v) => v.playbackRate), 1.5, 'no speed could be picked by touch')
  await page.evaluate(() => { document.querySelector('video').playbackRate = 1; if (document.fullscreenElement) void document.exitFullscreen() }); await wait(800)

  // Shorts: a swipe up brings the next one.
  await go('/shorts', 7000)
  const first = await page.evaluate(() => location.hash), [x, y] = await player(0.5)
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y: y + 200 }] })
  for (let i = 1; i <= 8; i++) await cdp.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x, y: y + 200 - i * 25 }] })
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] }); await wait(1500)
  assert.notEqual(await page.evaluate(() => location.hash), first, 'a swipe did not change the Short')
  console.log('tablet ok')
} finally {
  await cdp.send('Emulation.clearDeviceMetricsOverride'); await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: false })
  await browser.close()
}
