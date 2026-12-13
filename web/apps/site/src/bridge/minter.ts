import { CHANNEL, MINTER_URL, type MinterMessage } from '@capytube/protocol'

/**
 * Proof-of-origin tokens, made on youtube.com: a hidden frame of youtube.com where CapyTube
 * Bridge runs Google's BotGuard, as YouTube's own player does, and answers with tokens.
 */
let frame: Promise<Window> | null = null

function minterFrame(): Promise<Window> {
  frame ??= new Promise((resolve, reject) => {
    const iframe = document.createElement('iframe')
    iframe.src = MINTER_URL
    iframe.hidden = true
    const timer = setTimeout(() => { frame = null; reject(new Error('The youtube.com frame did not answer')) }, 15000)
    window.addEventListener('message', function ready(event: MessageEvent<MinterMessage>) {
      if (event.source !== iframe.contentWindow || event.data?.channel !== CHANNEL || event.data.direction !== 'minter-ready') return
      window.removeEventListener('message', ready)
      clearTimeout(timer)
      resolve(iframe.contentWindow!)
    })
    document.body.append(iframe)
  })
  return frame
}

/** Tokens for [bindings] (visitor data, video ids), in the same order. */
export async function mintTokens(bindings: string[]): Promise<string[]> {
  const target = await minterFrame()
  const id = crypto.randomUUID()
  return new Promise((resolve, reject) => {
    window.addEventListener('message', function answer(event: MessageEvent<MinterMessage>) {
      const data = event.data
      if (event.source !== target || data?.channel !== CHANNEL || data.direction !== 'minted' || data.id !== id) return
      window.removeEventListener('message', answer)
      if (data.ok) resolve(data.tokens)
      else reject(new Error(data.error))
    })
    target.postMessage({ channel: CHANNEL, direction: 'mint', id, bindings } satisfies MinterMessage, 'https://www.youtube.com')
  })
}
