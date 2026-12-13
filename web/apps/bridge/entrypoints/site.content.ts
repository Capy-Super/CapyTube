import { CHANNEL, PROTOCOL_VERSION, SITE_ORIGINS, isEnvelope } from '@capytube/protocol'

/**
 * Runs on CapyTube Web only. Passes the site's requests to the bridge and the answers back, so the
 * page itself never needs any extension API and works the same in Chrome, Edge and Firefox.
 */
export default defineContentScript({
  matches: SITE_ORIGINS.map((origin) => `${origin}/*`),
  runAt: 'document_start',
  main() {
    window.addEventListener('message', async (event) => {
      if (event.source !== window || !isEnvelope(event.data) || event.data.direction !== 'to-bridge') return
      const { id, request } = event.data
      try {
        const reply: unknown = await browser.runtime.sendMessage(request)
        window.postMessage({ channel: CHANNEL, direction: 'to-site', id, ok: true, reply }, window.location.origin)
      } catch (error) {
        window.postMessage({ channel: CHANNEL, direction: 'to-site', id, ok: false, error: String(error) }, window.location.origin)
      }
    })
    // Tells the site the bridge is here, so it can skip the install page.
    window.postMessage({ channel: CHANNEL, direction: 'hello', version: PROTOCOL_VERSION }, window.location.origin)
  },
})
