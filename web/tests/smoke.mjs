// End-to-end look at CapyTube Web with the bridge loaded: Home, search, watch; light and dark.
// Usage: node tests/smoke.mjs   (site running on :5173, bridge built). Screenshots go to $CAPY_SHOTS.
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'
import fs from 'node:fs'

const bridge = path.resolve('apps/bridge/.output/chrome-mv3')
const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const context = await chromium.launchPersistentContext(fs.mkdtempSync(path.join(os.tmpdir(), 'capy-smoke-')), {
  executablePath: process.env.CAPY_CHROME, headless: true, viewport: { width: 1440, height: 900 },
  args: [`--disable-extensions-except=${bridge}`, `--load-extension=${bridge}`, '--autoplay-policy=no-user-gesture-required'],
})
const page = await context.newPage()
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 300)}`))
page.on('console', (m) => ['warning', 'error'].includes(m.type()) && !m.text().includes('Failed to load resource') && console.log(`console ${m.type()}: ${m.text().slice(0, 400)}`))
const shot = async (name) => { await page.screenshot({ path: path.join(shots, `${name}.png`) }); console.log(`shot ${name}`) }

await page.goto('http://localhost:5173/')
await page.waitForTimeout(700)
await shot('1-splash')
const firstCard = page.locator('main a[href^="#/watch"]').first()
await firstCard.waitFor({ timeout: 45_000 })
console.log(`home cards: ${await page.locator('main a[href^="#/watch"]').count()}`)
await page.waitForTimeout(1500)
await shot('2-home-light')

await page.getByRole('searchbox').or(page.getByLabel(/search|tìm/i)).first().fill('lofi hip hop')
await page.waitForTimeout(900)
await shot('3-suggestions')
await page.keyboard.press('Enter')
await page.locator('main a[href^="#/watch"]').first().waitFor({ timeout: 30_000 })
console.log(`search cards: ${await page.locator('main a[href^="#/watch"]').count()}`)
await shot('4-search')

await page.locator('main a[href^="#/watch"]').filter({ hasNotText: /Live|Trực tiếp/ }).first().click()
await page.locator('video').waitFor()
await page.waitForTimeout(25_000)
const state = await page.evaluate(() => { const v = document.querySelector('video'); return { t: v.currentTime, paused: v.paused, w: v.videoWidth, h: v.videoHeight } })
console.log(`watch: ${JSON.stringify(state)}`)
await page.mouse.move(700, 400)
await page.mouse.move(720, 420)
await page.waitForTimeout(400)
await shot('5-watch-light')
await page.getByRole('button', { name: /Quality|Chất lượng/ }).click()
await page.waitForTimeout(400)
await shot('5b-quality-menu')
await page.keyboard.press('Escape')
await page.getByRole('button', { name: /Quality|Chất lượng/ }).click()

await page.locator('aside a[href^="#/watch"]').filter({ hasNotText: /Live|Trực tiếp/ }).first().click()
await page.waitForTimeout(20_000)
console.log(`next video: ${JSON.stringify(await page.evaluate(() => { const v = document.querySelector('video'); return { t: v.currentTime, w: v.videoWidth, h: v.videoHeight } }))}`)
await page.emulateMedia({ colorScheme: 'dark' })
await page.waitForTimeout(800)
await shot('6-watch-dark')
await page.goto('http://localhost:5173/#/')
await page.locator('main a[href^="#/watch"]').first().waitFor({ timeout: 45_000 })
await page.waitForTimeout(1500)
await shot('7-home-dark')
await page.goto('http://localhost:5173/#/watch?v=dQw4w9WgXcQ')
await page.waitForTimeout(15_000)
await page.mouse.move(700, 400)
await page.mouse.move(710, 410)
const captions = page.getByRole('button', { name: /Subtitles|Phụ đề/ })
if (await captions.count()) {
  await captions.click()
  await page.getByRole('menuitemradio').nth(1).click()
  await page.waitForTimeout(6000)
  console.log(`captions: ${await page.evaluate(() => [...document.querySelector('video').textTracks].filter((t) => t.mode === 'showing').map((t) => `${t.language} cues=${t.cues?.length ?? 0}`).join(','))}`)
} else console.log('captions: no subtitles button')
await page.mouse.move(705, 300)
await shot('9-captions')
await page.setViewportSize({ width: 390, height: 844 })
await page.waitForTimeout(800)
await shot('8-home-dark-phone')
await context.close()
