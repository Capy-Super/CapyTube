import { Minter } from '@capytube/minter'

interface TauriEvents {
  listen<T>(event: string, handler: (event: { payload: T }) => void): Promise<() => void>
  emitTo(target: string, event: string, payload: unknown): Promise<void>
}
interface MintRequest { id: string; bindings: string[] }

/**
 * Runs in CapyTube Desktop's hidden youtube.com window, so Google's BotGuard runs on youtube.com
 * as it does for YouTube's player. Answers the main window with proof-of-origin tokens. The main
 * window repeats a request until answered, so each request id is answered once.
 */
if (location.hostname === 'www.youtube.com') {
  window.addEventListener('DOMContentLoaded', () => {
    const events = (window as unknown as { __TAURI__: { event: TauriEvents } }).__TAURI__.event
    const minter = new Minter()
    const seen = new Set<string>()
    void events.listen<MintRequest>('mint', ({ payload: { id, bindings } }) => {
      if (seen.has(id)) return
      seen.add(id)
      minter.mint(bindings).then(
        (tokens) => events.emitTo('main', 'minted', { id, ok: true, tokens }),
        (error: unknown) => events.emitTo('main', 'minted', { id, ok: false, error: error instanceof Error ? error.message : String(error) }),
      )
    })
  })
}
