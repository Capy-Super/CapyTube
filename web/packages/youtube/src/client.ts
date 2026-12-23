import { Innertube, Platform, UniversalCache, type Types } from 'youtubei.js/web'
import type { Transport } from './transport'

// YouTube's player script is evaluated to unscramble stream addresses. Only page code may do this,
// which is why playback lives in the site and not in the extension.
Platform.shim.eval = (data: Types.BuildScriptResult, env: Record<string, Types.VMPrimative>) => {
  const properties: string[] = []
  if (env.n) properties.push(`n: exportedVars.nFunction(${JSON.stringify(env.n)})`)
  if (env.sig) properties.push(`sig: exportedVars.sigFunction(${JSON.stringify(env.sig)})`)
  return new Function(`${data.output}\nreturn { ${properties.join(', ')} }`)()
}

/** One YouTube session for the whole site, made on first use. */
export class YouTube {
  private session: Promise<Innertube> | null = null
  private guestSession: Promise<Innertube> | null = null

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
    this.guestSession ??= Innertube.create({ fetch: this.transport.fetch, lang: this._language, cache: new UniversalCache(true) }).catch((error: unknown) => {
      this.guestSession = null
      throw error
    })
    return this.guestSession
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
