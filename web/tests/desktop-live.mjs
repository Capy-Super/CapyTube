// Plays a live stream in CapyTube Desktop (needs `pnpm tauri dev` with the debug port, see desktop.mjs).
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'

const id = process.argv[2] ?? 'rFZHOHl-L8A'
const browser = await chromium.connectOverCDP('http://127.0.0.1:9333')
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
page.on('console', (m) => m.type() === 'error' && console.log(`console: ${m.text().slice(0, 300)}`))
await page.goto(`${page.url().replace(/#.*$/, '')}#/watch?v=${id}`)
await page.locator('video').waitFor()
await page.waitForTimeout(25_000)
console.log(`live: ${JSON.stringify(await page.evaluate(() => { const v = document.querySelector('video'); return { t: v?.currentTime, paused: v?.paused, w: v?.videoWidth, h: v?.videoHeight } }))}`)
console.log(`player text: ${(await page.locator('main').innerText()).slice(0, 120).replace(/\n/g, ' | ')}`)
await page.screenshot({ path: path.join(process.env.CAPY_SHOTS ?? os.tmpdir(), 'd-live.png') })
await browser.close()
