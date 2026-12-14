import { fetch as appFetch } from '@tauri-apps/plugin-http'
import { emitTo, listen } from '@tauri-apps/api/event'
import { invoke } from '@tauri-apps/api/core'
import type { Transport } from '@capytube/youtube'

const FROM_YOUTUBE = /(^|\.)(youtube\.com|googleapis\.com)$/

/**
 * The app's own HTTP (Rust, not the web view): no browser rules in between, and calls to YouTube
 * say they come from youtube.com, as CapyTube Bridge makes them say on the web.
 */
const api: typeof fetch = (input, init) => {
  const url = input instanceof Request ? input.url : String(input)
  // Plain Headers keep Origin, Referer and User-Agent, which a Request would drop.
  const headers = new Headers(input instanceof Request ? input.headers : undefined)
  new Headers(init?.headers).forEach((value, key) => headers.set(key, value))
  if (FROM_YOUTUBE.test(new URL(url).hostname)) {
    headers.set('Origin', 'https://www.youtube.com')
    headers.set('Referer', 'https://www.youtube.com/')
  }
  headers.set('User-Agent', navigator.userAgent)
  return appFetch(input, { ...init, headers })
}

interface Minted { id: string; ok: boolean; tokens?: string[]; error?: string }

/**
 * Proof-of-origin tokens from the app's hidden youtube.com window (see src-tauri/src/lib.rs).
 * The request is repeated until that window answers, since it may still be loading. When it
 * fails, the window is loaded again for the next try (the player asks again soon).
 */
async function mint(bindings: string[]): Promise<string[]> {
  try {
    return await mintOnce(bindings)
  } catch (error) {
    void invoke('reload_minter').catch(() => {})
    throw error
  }
}

async function mintOnce(bindings: string[]): Promise<string[]> {
  const id = crypto.randomUUID()
  let stop = () => {}
  let timer = 0
  try {
    return await new Promise<string[]>((resolve, reject) => {
      const deadline = Date.now() + 20_000
      void listen<Minted>('minted', ({ payload }) => {
        if (payload.id !== id) return
        if (payload.ok && payload.tokens) resolve(payload.tokens)
        else reject(new Error(payload.error ?? 'No tokens'))
      }).then((unlisten) => {
        stop = unlisten
        const ask = () => {
          if (Date.now() > deadline) return reject(new Error('The youtube.com window did not answer'))
          void emitTo('minter', 'mint', { id, bindings })
          timer = window.setTimeout(ask, 1500)
        }
        ask()
      })
    })
  } finally {
    clearTimeout(timer)
    stop()
  }
}

export const desktopTransport: Transport = {
  fetch: api,
  media: api,
  mint,
  // Kept by the app itself (src-tauri: account file), handed only to this window.
  cookie: () => invoke<string | null>('account_cookie'),
}

/**
 * Signing in to YouTube: Google's own page in a window of the app; the app keeps the YouTube
 * cookies it ends with. [onChange] hears when the account comes or goes.
 */
export const desktopAccount = {
  signIn: () => invoke<void>('sign_in'),
  signOut: () => invoke<void>('sign_out'),
  onChange: (changed: (signedIn: boolean) => void) => listen<boolean>('account', ({ payload }) => changed(payload)),
}

/** The window's own buttons, since CapyTube Desktop draws its own title bar. */
export async function windowAction(action: 'minimize' | 'maximize' | 'close') {
  const { getCurrentWindow } = await import('@tauri-apps/api/window')
  const window = getCurrentWindow()
  if (action === 'minimize') await window.minimize()
  else if (action === 'maximize') await window.toggleMaximize()
  else await window.close()
}

/** CapyTube Desktop's own updates (Tauri updater): the newer version on GitHub, signed with CapyTube's key. */
export const desktopUpdates = {
  version: async () => (await import('@tauri-apps/api/app')).getVersion(),
  find: async () => (await import('@tauri-apps/plugin-updater')).check(),
  restart: async () => (await import('@tauri-apps/plugin-process')).relaunch(),
}
