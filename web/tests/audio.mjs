// Sound-only mode on the web page with the bridge: the picture goes, sound keeps playing from the same place.
// Usage: node tests/audio.mjs   (site running on :5173, bridge built).
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'
import fs from 'node:fs'

const bridge = path.resolve('apps/bridge/.output/chrome-mv3')
const context = await chromium.launchPersistentContext(fs.mkdtempSync(path.join(os.tmpdir(), 'capy-audio-')), {
  executablePath: process.env.CAPY_CHROME, headless: true, viewport: { width: 1440, height: 900 },
  args: [`--disable-extensions-except=${bridge}`, `--load-extension=${bridge}`, '--autoplay-policy=no-user-gesture-required'],
})
const page = await context.newPage()
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
const state = () => page.evaluate(() => { const v = document.querySelector('video'); return { t: Math.round(v.currentTime), paused: v.paused, w: v.videoWidth } })
await page.goto('http://localhost:5173/#/watch?v=dQw4w9WgXcQ')
await page.locator('video').waitFor()
await page.waitForTimeout(15_000)
console.log('video:', JSON.stringify(await state()))
await page.mouse.move(700, 400)
await page.getByRole('button', { name: /Audio only|Chỉ nghe/ }).click()
await page.waitForTimeout(12_000)
console.log('audio only:', JSON.stringify(await state()))
await page.screenshot({ path: path.join(process.env.CAPY_SHOTS ?? os.tmpdir(), 'audio-only.png') })
await page.mouse.move(710, 410)
await page.getByRole('button', { name: /Audio only|Chỉ nghe/ }).click()
await page.waitForTimeout(12_000)
console.log('video again:', JSON.stringify(await state()))
await context.close()
