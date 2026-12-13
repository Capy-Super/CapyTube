// Checks CapyTube Desktop while `pnpm tauri dev` runs with
// WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS=--remote-debugging-port=9333: Home loads, a video plays.
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'

const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const browser = await chromium.connectOverCDP('http://127.0.0.1:9333')
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
page.on('console', (m) => ['warning', 'error'].includes(m.type()) && !m.text().includes('Tracking Prevention') && console.log(`console ${m.type()}: ${m.text().slice(0, 300)}`))
const shot = async (name) => { await page.screenshot({ path: path.join(shots, `${name}.png`) }); console.log(`shot ${name}`) }
const cards = page.locator('main a[href^="#/watch"]')

await page.goto(page.url().replace(/#.*$/, '') + '#/')
await page.reload()
await cards.first().waitFor({ timeout: 45_000 })
console.log(`home cards: ${await cards.count()}`)
await page.waitForTimeout(1200)
await shot('desktop-home')
await page.goto(page.url().replace(/#.*$/, '') + '#/watch?v=jfKfPfyJRdk')
await page.locator('video').waitFor()
await page.waitForTimeout(25_000)
console.log(`url: ${page.url()} | player text: ${await page.locator('main').innerText().then((t) => t.slice(0, 200))}`)
console.log(`watch: ${JSON.stringify(await page.evaluate(() => { const v = document.querySelector('video'); return { t: v.currentTime, paused: v.paused, w: v.videoWidth, h: v.videoHeight } }))}`)
await page.evaluate(() => { document.querySelector('video').currentTime = 300 })
await page.waitForTimeout(10_000)
console.log(`after seek: ${JSON.stringify(await page.evaluate(() => { const v = document.querySelector('video'); return { t: v.currentTime, paused: v.paused, w: v.videoWidth } }))}`)
await page.mouse.move(600, 400)
await shot('desktop-watch')
await browser.close()
