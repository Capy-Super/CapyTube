// Prints the bridge's dynamic rules and what one of its own requests to YouTube returns.
import { chromium } from '@playwright/test'
import path from 'node:path'
import os from 'node:os'
import fs from 'node:fs'
const bridge = path.resolve('apps/bridge/.output/chrome-mv3')
const context = await chromium.launchPersistentContext(fs.mkdtempSync(path.join(os.tmpdir(), 'capy-rules-')), {
  executablePath: process.env.CAPY_CHROME, headless: true,
  args: [`--disable-extensions-except=${bridge}`, `--load-extension=${bridge}`],
})
let [worker] = context.serviceWorkers()
worker ??= await context.waitForEvent('serviceworker')
await new Promise((r) => setTimeout(r, 1500))
console.log('session rules:', (await worker.evaluate(() => chrome.declarativeNetRequest.getSessionRules())).length)
console.log(await worker.evaluate(async () => {
  const r = await fetch('https://www.youtube.com/youtubei/v1/player?prettyPrint=false', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ context: { client: { clientName: 'WEB', clientVersion: '2.20251201.01.00' } }, videoId: 'aqz-KE-bpKQ' }) })
  return `${r.status} ${(await r.text()).slice(0, 60)}`
}))
await context.close()
