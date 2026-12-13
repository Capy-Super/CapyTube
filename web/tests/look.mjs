// Screenshots of the desktop layout with the bridge loaded: Home, search, watch, settings; light and dark.
// Usage: node tests/look.mjs   (site running on :5173, bridge built). Screenshots go to $CAPY_SHOTS.
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'
import fs from 'node:fs'

const bridge = path.resolve('apps/bridge/.output/chrome-mv3')
const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const context = await chromium.launchPersistentContext(fs.mkdtempSync(path.join(os.tmpdir(), 'capy-look-')), {
  executablePath: process.env.CAPY_CHROME, headless: true, viewport: { width: 1440, height: 900 },
  args: [`--disable-extensions-except=${bridge}`, `--load-extension=${bridge}`, '--autoplay-policy=no-user-gesture-required'],
})
const page = await context.newPage()
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
const shot = async (name) => { await page.screenshot({ path: path.join(shots, `${name}.png`) }); console.log(`shot ${name}`) }
const cards = page.locator('main a[href^="#/watch"]')

for (const scheme of ['light', 'dark']) {
  await page.emulateMedia({ colorScheme: scheme })
  await page.goto('http://localhost:5173/#/')
  await cards.first().waitFor({ timeout: 45_000 })
  await page.waitForTimeout(1500)
  await shot(`home-${scheme}`)
  await page.keyboard.press('/')
  await page.keyboard.type('lofi hip hop')
  await page.waitForTimeout(900)
  await shot(`suggest-${scheme}`)
  await page.keyboard.press('Enter')
  await cards.first().waitFor({ timeout: 30_000 })
  await page.waitForTimeout(1200)
  await shot(`search-${scheme}`)
  await cards.filter({ hasNotText: /Live|Trực tiếp/ }).first().click()
  await page.locator('aside a[href^="#/watch"]').first().waitFor({ timeout: 30_000 })
  await page.waitForTimeout(8000)
  await page.mouse.move(600, 400)
  await page.mouse.move(610, 410)
  await shot(`watch-${scheme}`)
  await page.goto('http://localhost:5173/#/settings')
  await page.waitForTimeout(800)
  await shot(`settings-${scheme}`)
}
await context.close()
