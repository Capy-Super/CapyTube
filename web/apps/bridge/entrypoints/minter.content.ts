import { Minter } from '@capytube/minter'
import { CHANNEL, SITE_ORIGINS, type MinterMessage } from '@capytube/protocol'

/**
 * Runs in the hidden youtube.com frame that CapyTube Web embeds, in the page's own world, so
 * Google's BotGuard script runs on youtube.com as it does for YouTube's player. Answers the site
 * with proof-of-origin tokens for the bindings it asks for (visitor data, video ids).
 */
export default defineContentScript({
  matches: ['https://www.youtube.com/robots.txt*'],
  allFrames: true,
  world: 'MAIN',
  runAt: 'document_idle',
  main() {
    if (window.top === window) return
    const minter = new Minter()
    window.addEventListener('message', async (event: MessageEvent<MinterMessage>) => {
      if (!(SITE_ORIGINS as readonly string[]).includes(event.origin) || event.data?.channel !== CHANNEL || event.data.direction !== 'mint') return
      const { id, bindings } = event.data
      const reply = (message: MinterMessage) => (event.source as Window).postMessage(message, event.origin)
      try {
        reply({ channel: CHANNEL, direction: 'minted', id, ok: true, tokens: await minter.mint(bindings) })
      } catch (error) {
        reply({ channel: CHANNEL, direction: 'minted', id, ok: false, error: error instanceof Error ? error.message : String(error) })
      }
    })
    for (const origin of SITE_ORIGINS) window.parent.postMessage({ channel: CHANNEL, direction: 'minter-ready' } satisfies MinterMessage, origin)
  },
})
