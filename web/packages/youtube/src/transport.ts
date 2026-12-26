/**
 * How the data layer reaches YouTube. The site implements it with CapyTube Bridge; tests can
 * implement it with plain fetch. Nothing in this package knows about windows or extensions.
 */
export interface Transport {
  /** Calls YouTube's API (youtube.com, googleapis.com). */
  fetch: typeof fetch
  /** Fetches video from googlevideo.com; the page's own fetch when left out. */
  media?: typeof fetch
  /** Proof-of-origin tokens for the given bindings (visitor data, video ids), made on youtube.com. */
  mint(bindings: string[]): Promise<string[]>
  /** The signed-in account's YouTube cookies, when there is one (CapyTube Desktop only). */
  cookie?: () => Promise<string | null | undefined>
  /** Has Google sign the account in to YouTube again, unseen; false when it wants the viewer for that. */
  renew?: () => Promise<boolean>
}
