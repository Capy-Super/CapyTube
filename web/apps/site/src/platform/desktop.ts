import { emitTo, listen } from '@tauri-apps/api/event'
import { invoke } from '@tauri-apps/api/core'
import type { Transport } from '@capytube/youtube'
import { piece } from '../shared/diagnostics'

const FROM_YOUTUBE = /(^|\.)(youtube\.com|googleapis\.com)$/
const VIDEO = /(^|\.)googlevideo\.com$/

interface Head { status: number; statusText: string; url: string; headers: [string, string][] }
let calls = 0

/**
 * The app's own HTTP (src-tauri/src/net.rs, not the web view): no browser rules in between, and
 * calls to YouTube say they come from youtube.com, as CapyTube Bridge makes them say on the web.
 */
const api: typeof fetch = async (input, init) => {
  const request = new Request(input, init)
  const { hostname } = new URL(request.url)
  // Read from what was passed: a Request drops Origin, Referer and User-Agent.
  const headers = new Headers(request.headers)
  if (input instanceof Request) input.headers.forEach((value, key) => headers.set(key, value))
  new Headers(init?.headers).forEach((value, key) => headers.set(key, value))
  if (FROM_YOUTUBE.test(hostname)) {
    headers.set('Origin', 'https://www.youtube.com')
    headers.set('Referer', 'https://www.youtube.com/')
  }
  headers.set('User-Agent', navigator.userAgent)
  const video = VIDEO.test(hostname)
  if (video) headers.set('Accept-Encoding', 'identity')
  const body = request.body ? Array.from(new Uint8Array(await request.arrayBuffer())) : null

  const { signal } = request
  signal.throwIfAborted()
  const id = ++calls
  const close = () => void invoke('net_close', { id }).catch(() => {})
  signal.addEventListener('abort', close, { once: true })
  const from = performance.now()
  let head: Head
  try {
    head = await invoke<Head>('net_open', { id, url: request.url, method: request.method, headers: [...headers], body })
  } catch (error) {
    signal.removeEventListener('abort', close)
    throw signal.aborted ? signal.reason : new TypeError(String(error))
  }
  // Aborted while it was being opened: the close may have come before there was a call to close.
  if (signal.aborted) {
    close()
    throw signal.reason
  }
  const first = performance.now() - from
  let bytes = 0
  const done = () => {
    signal.removeEventListener('abort', close)
    if (video && bytes) piece(first, performance.now() - from, bytes)
  }
  const stream = new ReadableStream<Uint8Array<ArrayBuffer>>({
    async pull(controller) {
      try {
        const chunk = new Uint8Array(await invoke<ArrayBuffer>('net_read', { id }))
        if (chunk.byteLength) {
          bytes += chunk.byteLength
          return controller.enqueue(chunk)
        }
        done()
        controller.close()
      } catch (error) {
        done()
        controller.error(signal.aborted ? signal.reason : new TypeError(String(error)))
      }
    },
    cancel() {
      done()
      close()
    },
  }, { highWaterMark: 0 })
  const empty = [204, 205, 304].includes(head.status) || request.method === 'HEAD'
  if (empty) { done(); close() }
  const response = new Response(empty ? null : stream, { status: head.status, statusText: head.statusText, headers: head.headers })
  Object.defineProperty(response, 'url', { value: head.url })
  return response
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
  // From the web views' own cookie store (src-tauri), handed only to this window.
  cookie: () => invoke<string | null>('account_cookie'),
  renew: () => invoke<boolean>('renew_account'),
}

/**
 * Signing in to YouTube: Google's own page in a window of the app; the YouTube cookies it ends
 * with stay in the web views' store. [onChange] hears when the account comes or goes.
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
