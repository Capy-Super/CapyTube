/**
 * The messages between CapyTube Web and CapyTube Bridge.
 *
 * The site posts a {@link BridgeRequest} to its own window; the bridge's content script on the site
 * passes it to the extension, which answers with a {@link BridgeReply} carrying the same id.
 * Both sides import this file, so a change here is a change to both.
 */

/** Bumped when a message changes shape. The site refuses a bridge older than it needs. */
export const PROTOCOL_VERSION = 1

/** Pages that may talk to the bridge: the published site and local development. */
export const SITE_ORIGINS = ['https://capy-super.github.io', 'http://localhost:5173', 'http://127.0.0.1:5173'] as const

/** Hosts the bridge opens to the site. */
export const YOUTUBE_HOSTS = ['youtube.com', 'googlevideo.com', 'ytimg.com', 'ggpht.com', 'google.com', 'googleapis.com'] as const

/** Hosts that expect calls to come from youtube.com: the bridge's own calls are made to look so. */
export const FROM_YOUTUBE_HOSTS = ['youtube.com', 'googleapis.com'] as const

/** Marks our messages among everything else posted to the window. */
export const CHANNEL = 'capytube-bridge'

export interface FetchRequest {
  kind: 'fetch'
  url: string
  method: string
  headers: Record<string, string>
  /** Text bodies only: InnerTube speaks JSON. */
  body?: string
  /** Send the browser's YouTube cookies and sign the request as the account. */
  signedIn?: boolean
}

export interface FetchReply {
  status: number
  statusText: string
  headers: Record<string, string>
  /** Base64 when the answer is not text. */
  body: string
  base64: boolean
}

export interface PingReply {
  version: number
  extension: string
}

export interface Requests {
  ping: { request: { kind: 'ping' }; reply: PingReply }
  fetch: { request: FetchRequest; reply: FetchReply }
}

export type Kind = keyof Requests
export type BridgeRequest = Requests[Kind]['request']

/**
 * Proof-of-origin tokens are made on youtube.com, inside a hidden frame of
 * {@link MINTER_URL} that the site embeds; the bridge's script in that frame answers.
 */
export const MINTER_URL = 'https://www.youtube.com/robots.txt'

export type MinterMessage =
  | { channel: typeof CHANNEL; direction: 'minter-ready' }
  | { channel: typeof CHANNEL; direction: 'mint'; id: string; bindings: string[] }
  | { channel: typeof CHANNEL; direction: 'minted'; id: string; ok: true; tokens: string[] }
  | { channel: typeof CHANNEL; direction: 'minted'; id: string; ok: false; error: string }

/** What crosses the window: a request from the site, or the bridge's answer to one. */
export type Envelope =
  | { channel: typeof CHANNEL; direction: 'to-bridge'; id: string; request: BridgeRequest }
  | { channel: typeof CHANNEL; direction: 'to-site'; id: string; ok: true; reply: unknown }
  | { channel: typeof CHANNEL; direction: 'to-site'; id: string; ok: false; error: string }
  | { channel: typeof CHANNEL; direction: 'hello'; version: number }

export function isEnvelope(data: unknown): data is Envelope {
  return typeof data === 'object' && data !== null && (data as { channel?: unknown }).channel === CHANNEL
}
