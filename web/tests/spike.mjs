// M0 check: open the site with the bridge loaded, play one video per client, print the log.
// Usage: node tests/spike.mjs [client ...]   (the site must be running on :5173)
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'
import fs from 'node:fs'

const bridge = path.resolve('apps/bridge/.output/chrome-mv3')
const clients = process.argv.slice(2).length ? process.argv.slice(2) : ['ANDROID_VR', 'IOS', 'TV', 'WEB_EMBEDDED']
const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'capy-spike-'))
const context = await chromium.launchPersistentContext(profile, {
  executablePath: process.env.CAPY_CHROME, channel: process.env.CAPY_CHROME ? undefined : 'chromium', headless: true,
  args: [`--disable-extensions-except=${bridge}`, `--load-extension=${bridge}`, '--autoplay-policy=no-user-gesture-required', '--user-agent=Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Safari/537.36'],
})
for (const client of clients) {
  const page = await context.newPage()
  page.on('console', (m) => m.type() === 'error' && console.log(`  console: ${m.text().slice(0, 200)}`))
  page.on('pageerror', (e) => console.log(`  page error: ${e.message.slice(0, 300)}`))
  await page.goto('http://localhost:5173/')
  await page.getByTestId('bridge').filter({ hasText: /bridge v|no bridge/ }).waitFor()
  console.log(`== ${client}: ${await page.getByTestId('bridge').textContent()}`)
  await page.locator('select').selectOption(client)
  if (process.env.CAPY_TOKEN) await page.getByLabel('PO token').check()
  await page.getByRole('button', { name: 'Play' }).click()
  if (process.env.CAPY_SEEK) {
    await page.waitForTimeout(40_000)
    await page.evaluate((to) => { document.querySelector('video').currentTime = to }, Number(process.env.CAPY_SEEK))
    console.log(`  seeked to ${process.env.CAPY_SEEK}s`)
  }
  await page.waitForTimeout(Number(process.env.CAPY_SECONDS ?? 80) * 1000)
  const state = await page.evaluate(() => { const v = document.querySelector('video'); return v && { t: v.currentTime, paused: v.paused, error: v.error?.message, w: v.videoWidth, h: v.videoHeight } })
  console.log(`  video: ${JSON.stringify(state)}`)
  console.log((await page.getByTestId('log').textContent()).split('\n').reverse().map((l) => `  ${l}`).join('\n'))
  await page.close()
}
await context.close()
