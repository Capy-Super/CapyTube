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

/** One YouTube session for the whole site, made on first use. */
export class YouTube {
  private session: Promise<Innertube> | null = null
  private guestSession: Promise<Innertube> | null = null
  private forgotten: Promise<unknown> = Promise.resolve()
  /** YouTube refused video to the session with no account, twice: play with the account, when there is one. */
  guestRefused = false

  constructor(readonly transport: Transport, private _language: string) {}

  get language(): string {
    return this._language
  }

  innertube(): Promise<Innertube> {
    this.session ??= (async () => Innertube.create({
      fetch: this.transport.fetch,
      lang: this._language,
      cache: new UniversalCache(true),
      // Signed in: YouTube answers for the account (its Home, subscriptions, history).
      cookie: (await this.transport.cookie?.()) ?? undefined,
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
    if (language) this._language = language
  }
}
