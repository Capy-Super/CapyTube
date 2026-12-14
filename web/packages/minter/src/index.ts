import { BotGuardClient, getChallenge } from 'bgutils-js/botguard'
import { WebPoMinter } from 'bgutils-js/webpo'
import { buildURL, getHeaders } from 'bgutils-js/utils'
import type { WebPoSignalOutput } from 'bgutils-js/shared-types'

/** The key YouTube's web player uses with Google's attestation service. */
const REQUEST_KEY = 'O43z0dpjhgX20SCx4KAo'

/**
 * Proof-of-origin tokens, made the way YouTube's own player makes them: Google's BotGuard runs
 * in this page, which must be on youtube.com. Used by CapyTube Bridge (in a hidden youtube.com
 * frame) and by CapyTube Desktop (in a hidden youtube.com window).
 */
export class Minter {
  private minter: Promise<{ minter: WebPoMinter; until: number }> | null = null

  /** Tokens for [bindings] (visitor data, video ids), in the same order. */
  async mint(bindings: string[]): Promise<string[]> {
    try {
      // The integrity token runs out (hours): tokens minted from an old one are refused, and
      // YouTube then stops sending video after a minute. Make a new one before that.
      if (this.minter && (await this.minter).until < Date.now()) this.minter = null
      this.minter ??= createMinter()
      const { minter } = await this.minter
      return await Promise.all(bindings.map((b) => minter.mintAsWebsafeString(b)))
    } catch (error) {
      this.minter = null
      throw error
    }
  }
}

async function createMinter(): Promise<{ minter: WebPoMinter; until: number }> {
  const challenge = await getChallenge({ requestKey: REQUEST_KEY, fetchFunction: fetch.bind(window) })
  const script = challenge.interpreterJavascript?.privateDoNotAccessOrElseSafeScriptWrappedValue
  if (!script || !challenge.program || !challenge.globalName) throw new Error('No BotGuard challenge')
  new Function(script)()
  const client = await BotGuardClient.create({ program: challenge.program, globalName: challenge.globalName, globalObject: window })
  const signals: WebPoSignalOutput = []
  const response = await client.snapshot({ webPoSignalOutput: signals })
  const answer = await fetch(buildURL('GenerateIT', false), { method: 'POST', headers: getHeaders(), body: JSON.stringify([REQUEST_KEY, response]) })
  if (!answer.ok) throw new Error(`Integrity token refused: ${answer.status}`)
  const [integrityToken, estimatedTtlSecs, mintRefreshThreshold, websafeFallbackToken] = (await answer.json()) as [string, number, number, string]
  const minter = await WebPoMinter.create({ integrityToken, estimatedTtlSecs, mintRefreshThreshold, websafeFallbackToken }, signals)
  return { minter, until: Date.now() + Math.max(60, (estimatedTtlSecs ?? 3600) - (mintRefreshThreshold ?? 120)) * 1000 }
}
