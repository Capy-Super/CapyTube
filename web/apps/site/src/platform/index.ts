import type { Transport } from '@capytube/youtube'
import { bridgeTransport } from '../bridge'
import { desktopAccount, desktopTransport, desktopUpdates } from './desktop'

export { windowAction } from './desktop'

/**
 * Where CapyTube runs: as a web page with CapyTube Bridge, or as CapyTube Desktop (built with
 * `vite --mode desktop`). The unused side is left out of each build.
 */
export const isDesktop = import.meta.env.MODE === 'desktop'

export const transport: Transport = isDesktop ? desktopTransport : bridgeTransport

/** Signing in to YouTube; CapyTube Desktop only (the web page has no safe place for the account). */
export const account = isDesktop ? desktopAccount : null

/** Updating the app itself; CapyTube Desktop only (the web page is always the newest). */
export const updates = isDesktop ? desktopUpdates : null
