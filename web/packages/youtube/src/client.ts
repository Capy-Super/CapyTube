import { Innertube, Parser, Platform, UniversalCache, YTNodes, type Types } from 'youtubei.js/web'
import type { Transport } from './transport'

// YouTube's player script is evaluated to unscramble stream addresses. Only page code may do this,
// which is why playback lives in the site and not in the extension.
Platform.shim.eval = (data: Types.BuildScriptResult, env: Record<string, Types.VMPrimative>) => {
  const properties: string[] = []
  if (env.n) properties.push(`n: exportedVars.nFunction(${JSON.stringify(env.n)})`)
  if (env.sig) properties.push(`sig: exportedVars.sigFunction(${JSON.stringify(env.sig)})`)
  return new Function(`${data.output}\nreturn { ${properties.join(', ')} }`)()
}

// youtubei.js drops the little picture after a name in a card's text: the verified tick.
class ContentMetadataView extends YTNodes.ContentMetadataView {
  static override type = 'ContentMetadataView'
  constructor(data: { metadataRows?: { metadataParts?: { icon?: { name?: string } }[] }[] }) {
    super(data)
    this.metadata_rows.forEach((row, i) => row.metadata_parts?.forEach((part, j) => Object.assign(part, { icon: data.metadataRows?.[i]?.metadataParts?.[j]?.icon?.name })))
  }
}
Parser.addRuntimeParser('ContentMetadataView', ContentMetadataView)

// Nor does it know the new place of a Short's views: a second row under the title.
class ShortsLockupView extends YTNodes.ShortsLockupView {
  static override type = 'ShortsLockupView'
  constructor(data: { overlayMetadata: { secondRow?: { metadataParts?: { text?: { content?: string } }[] } } }) {
    super(data)
    const views = data.overlayMetadata.secondRow?.metadataParts?.[0]?.text?.content
    if (views) Object.assign(this.overlay_metadata, { secondary_text: { text: views } })
  }
}
Parser.addRuntimeParser('ShortsLockupView', ShortsLockupView)

/** What is always answered for the account when it is signed in: its Home, its lists, its name. */
const FOR_ACCOUNT = /^\/$|\/(browse|guide|accounts_list)$/
/** YouTube does not refuse a sign-in it no longer takes: it answers 200, as to a guest. */
const AS_GUEST = /"key":"logged_in","value":"0"/

/** One YouTube session for the whole site, made on first use. */
export class YouTube {
  private session: Promise<Innertube> | null = null
  private guestSession: Promise<Innertube> | null = null
  private forgotten: Promise<unknown> = Promise.resolve()
  /** YouTube refused video to the session with no account, twice: play with the account, when there is one. */
  guestRefused = false
  private hear: (state: 'renewed' | 'ended') => void = () => {}
  /** The sign-in is over: go on as a guest until reset(). */
  private ended = false
  private renewals = 0
  private renewing: Promise<void> | null = null

  constructor(readonly transport: Transport, private _language: string) {}

  get language(): string {
    return this._language
  }

  /** [hear] is told when YouTube had dropped the sign-in: it was renewed, or the viewer has to sign in again. */
  onSignIn(hear: (state: 'renewed' | 'ended') => void) {
    this.hear = hear
  }

  /**
   * The transport's fetch for the signed-in account. An answer meant for a guest is not passed on
   * as the account's (an empty Home, no channels): the sign-in is renewed and the call made again.
   */
  readonly fetch: typeof fetch = async (input, init) => {
    const { fetch, renew } = this.transport
    const cookie = new Headers(init?.headers ?? (input instanceof Request ? input.headers : undefined)).get('cookie')
    const { pathname } = new URL(input instanceof Request ? input.url : input)
    if (!renew || !cookie?.includes('SAPISID=') || !FOR_ACCOUNT.test(pathname)) return fetch(input, init)
    if (this.ended) throw new Error('YouTube ended the sign-in')
    const sent = this.renewals
    const answer = await fetch(input, init)
    if (!AS_GUEST.test(await answer.clone().text())) return answer
    if (sent === this.renewals) {
      this.renewing ??= renew().catch(() => false).then((renewed) => {
        this.renewals++
        this.renewing = null
        if (renewed) this.hear('renewed')
      })
      await this.renewing
    }
    const again = await fetch(input, init)
    if (!AS_GUEST.test(await again.clone().text())) return again
    if (!this.ended) {
      this.ended = true
      this.session = null
      this.hear('ended')
    }
    throw new Error('YouTube ended the sign-in')
  }

  innertube(): Promise<Innertube> {
    this.session ??= (async () => Innertube.create({
      fetch: this.fetch,
      lang: this._language,
      cache: new UniversalCache(true),
      // Signed in: YouTube answers for the account (its Home, subscriptions, history).
      cookie: (this.ended ? undefined : await this.transport.cookie?.()) ?? undefined,
    }))().catch((error: unknown) => {
      this.session = null
      throw error
    })
    return this.session
  }

  /**
   * A session with no account, tried first for playback: it starts at once, where YouTube makes an
   * account without Premium wait some seconds. The account follows when YouTube asks for one (play()).
   */
  guest(): Promise<Innertube> {
    this.guestSession ??= this.forgotten.then(() => Innertube.create({ fetch: this.transport.fetch, lang: this._language, cache: new UniversalCache(true) })).catch((error: unknown) => {
      this.guestSession = null
      throw error
    })
    return this.guestSession
  }

  /**
   * Forgets the session with no account, also the copy kept on disk. YouTube lets about one in
   * eight see only the first minute of any video, and the copy would bring that one back for ever.
   */
  forgetGuest() {
    this.guestSession = null
    this.forgotten = new UniversalCache(true).remove('innertube_session_data').catch(() => undefined)
  }

  /** After signing in or out, or a language change. */
  reset(language?: string) {
    // The same language again (the page just opened): nothing to make anew.
    if (language === this._language) return
    this.session = null
    this.guestSession = null
    this.ended = false
    if (language) this._language = language
  }
}
