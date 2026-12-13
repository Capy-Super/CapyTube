import { CHANNEL, isEnvelope, type BridgeRequest, type FetchReply, type Kind, type Requests } from '@capytube/protocol'

/** Talks to CapyTube Bridge through the window: its content script on this site answers. */
const waiting = new Map<string, { resolve: (value: unknown) => void; reject: (error: Error) => void }>()
let version: number | null = null

window.addEventListener('message', (event) => {
  if (event.source !== window || !isEnvelope(event.data)) return
  const data = event.data
  if (data.direction === 'hello') version = data.version
  if (data.direction !== 'to-site') return
  const call = waiting.get(data.id)
  if (!call) return
  waiting.delete(data.id)
  if (data.ok) call.resolve(data.reply)
  else call.reject(new Error(data.error))
})

export function ask<K extends Kind>(request: Requests[K]['request']): Promise<Requests[K]['reply']> {
  const id = crypto.randomUUID()
  return new Promise((resolve, reject) => {
    waiting.set(id, { resolve: resolve as (value: unknown) => void, reject })
    window.postMessage({ channel: CHANNEL, direction: 'to-bridge', id, request: request as BridgeRequest }, window.location.origin)
  })
}

/**
 * The bridge's protocol version, or null when it is not installed. Asks rather than waiting for
 * its hello, which may have been posted before this page was listening.
 */
export function bridgeVersion(timeoutMs = 1500): Promise<number | null> {
  if (version !== null) return Promise.resolve(version)
  const timeout = new Promise<null>((resolve) => setTimeout(() => resolve(null), timeoutMs))
  return Promise.race([ask<'ping'>({ kind: 'ping' }).then((reply) => (version = reply.version)), timeout])
}

/** fetch() through the bridge: YouTube's API answers the bridge, which hands the answer back. */
export async function bridgeFetch(input: RequestInfo | URL, init?: RequestInit): Promise<Response> {
  const request = new Request(input, init)
  const headers: Record<string, string> = {}
  request.headers.forEach((value, name) => (headers[name] = value))
  const body = request.method === 'GET' || request.method === 'HEAD' ? undefined : await request.text()
  const reply: FetchReply = await ask<'fetch'>({ kind: 'fetch', url: request.url, method: request.method, headers, body })
  const payload = reply.base64 ? Uint8Array.from(atob(reply.body), (c) => c.charCodeAt(0)) : reply.body
  const empty = reply.status === 204 || reply.status === 304 || request.method === 'HEAD'
  return new Response(empty ? null : payload, { status: reply.status, statusText: reply.statusText, headers: reply.headers })
}
