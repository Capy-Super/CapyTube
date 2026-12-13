// Screenshots of CapyTube Desktop's pages (needs `pnpm tauri dev` with the debug port, see desktop.mjs):
// channel, subscriptions, library, watch; light and dark.
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'

const shots = process.env.CAPY_SHOTS ?? os.tmpdir()
const browser = await chromium.connectOverCDP('http://127.0.0.1:9333')
const page = browser.contexts().flatMap((c) => c.pages()).find((p) => !p.url().includes('youtube.com'))
page.on('pageerror', (e) => console.log(`page error: ${e.message.slice(0, 200)}`))
const base = page.url().replace(/#.*$/, '')
const go = async (hash, wait = 2500) => { await page.goto(`${base}#${hash}`); await page.waitForTimeout(wait) }
const shot = async (name) => { await page.screenshot({ path: path.join(shots, `${name}.png`) }); console.log(`shot ${name}`) }

for (const id of ['UCSJ4gkVC6NrvII8umztf0Ow', 'UCX6OQ3DkcsbYNE6H8uQQuVA', 'UCBJycsmduvYEL83R_U4JriQ']) {
  await go(`/channel/${id}`, 1000)
  const button = page.getByRole('button', { name: /^(Subscribe|Đăng ký)$/ })
  await button.waitFor({ timeout: 30_000 })
  await button.click()
}
await page.waitForTimeout(2500)
await shot('d-channel-light')
await go('/watch?v=jfKfPfyJRdk', 12_000)
await page.getByRole('button', { name: /^(Save|Lưu)$/ }).click()
await page.mouse.move(600, 400)
await shot('d-watch-light')
await go('/subscriptions', 8000)
await shot('d-subs-light')
await go('/library')
await shot('d-library-light')
await page.emulateMedia({ colorScheme: 'dark' })
await go('/subscriptions', 3000)
await shot('d-subs-dark')
await go('/library')
await shot('d-library-dark')
await page.emulateMedia({ colorScheme: 'light' })
await browser.close()
