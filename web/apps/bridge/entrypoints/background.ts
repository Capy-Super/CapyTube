import type { Browser } from 'wxt/browser'
import { FROM_YOUTUBE_HOSTS, PROTOCOL_VERSION, SITE_ORIGINS, YOUTUBE_HOSTS, type BridgeRequest, type FetchReply, type FetchRequest } from '@capytube/protocol'

/**
 * The bridge. Two jobs:
 * - Video and pictures: rules that let CapyTube Web read answers from YouTube's servers, so the
 *   player fetches them directly and nothing passes through the extension.
 * - API calls: done here, where the browser allows calls to YouTube, then handed back.
 */
export default defineBackground(() => {
  // Every time the worker starts: the rules replace themselves, so this is safe to repeat.
  openToSite().catch((error: unknown) => console.error('CapyTube Bridge: rules not set', error))

  browser.runtime.onMessage.addListener((message: BridgeRequest, _sender, respond) => {
    handle(message).then(respond, (error: unknown) => respond({ error: String(error) }))
    return true
  })
})

async function handle(request: BridgeRequest): Promise<unknown> {
  switch (request.kind) {
    case 'ping':
      return { version: PROTOCOL_VERSION, extension: browser.runtime.getManifest().version }
    case 'fetch':
      return proxy(request)
  }
}

const TEXT = /^(text\/|application\/(json|javascript|x-javascript|xml|x-www-form-urlencoded))/

async function proxy(request: FetchRequest): Promise<FetchReply> {
  const answer = await fetch(request.url, {
    method: request.method,
    headers: request.headers,
    body: request.body,
    credentials: request.signedIn ? 'include' : 'omit',
  })
  const type = answer.headers.get('content-type') ?? ''
  const headers: Record<string, string> = {}
  answer.headers.forEach((value, name) => (headers[name] = value))
  if (TEXT.test(type) || type === '') {
    return { status: answer.status, statusText: answer.statusText, headers, body: await answer.text(), base64: false }
  }
  const bytes = new Uint8Array(await answer.arrayBuffer())
  let binary = ''
  for (let i = 0; i < bytes.length; i += 0x8000) binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000))
  return { status: answer.status, statusText: answer.statusText, headers, body: btoa(binary), base64: true }
}

/** Lets the site's own requests read YouTube's answers: video segments, pictures, captions. */
async function openToSite() {
  const initiatorDomains = SITE_ORIGINS.map((origin) => new URL(origin).hostname)
  const rules: Browser.declarativeNetRequest.Rule[] = YOUTUBE_HOSTS.map((host, i) => ({
    id: i + 1,
    priority: 1,
    condition: { requestDomains: [host], initiatorDomains: [...new Set(initiatorDomains)] },
    action: {
      type: 'modifyHeaders' as Browser.declarativeNetRequest.RuleActionType,
      responseHeaders: [
        { header: 'access-control-allow-origin', operation: 'set' as Browser.declarativeNetRequest.HeaderOperation, value: '*' },
        { header: 'access-control-expose-headers', operation: 'set' as Browser.declarativeNetRequest.HeaderOperation, value: '*' },
      ],
    },
  }))
  // The site may embed youtube.com's minter frame (see MINTER_URL); nowhere else is it allowed.
  rules.push({
    id: 101,
    priority: 1,
    condition: { urlFilter: '||www.youtube.com/robots.txt', resourceTypes: ['sub_frame' as Browser.declarativeNetRequest.ResourceType], initiatorDomains: [...new Set(initiatorDomains)] },
    action: {
      type: 'modifyHeaders' as Browser.declarativeNetRequest.RuleActionType,
      responseHeaders: [
        { header: 'x-frame-options', operation: 'remove' as Browser.declarativeNetRequest.HeaderOperation },
        { header: 'content-security-policy', operation: 'remove' as Browser.declarativeNetRequest.HeaderOperation },
      ],
    },
  })
  // The bridge's own calls (no tab) look like they come from youtube.com, as YouTube expects.
  rules.push({
    id: 100,
    priority: 1,
    condition: { requestDomains: [...FROM_YOUTUBE_HOSTS], tabIds: [-1] },
    action: {
      type: 'modifyHeaders' as Browser.declarativeNetRequest.RuleActionType,
      requestHeaders: [
        { header: 'origin', operation: 'set' as Browser.declarativeNetRequest.HeaderOperation, value: 'https://www.youtube.com' },
        { header: 'referer', operation: 'set' as Browser.declarativeNetRequest.HeaderOperation, value: 'https://www.youtube.com/' },
      ],
    },
  })
  // Session rules: the only kind that may match the bridge's own requests (tabIds), and set
  // again whenever the worker starts.
  const old = await browser.declarativeNetRequest.getSessionRules()
  await browser.declarativeNetRequest.updateSessionRules({ removeRuleIds: old.map((r) => r.id), addRules: rules })
}
