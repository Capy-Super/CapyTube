import type { Transport } from '@capytube/youtube'
import { bridgeFetch, bridgeVersion } from './messages'
import { mintTokens } from './minter'

export { bridgeVersion }

/** How the site reaches YouTube: everything goes through CapyTube Bridge in this browser. */
export const bridgeTransport: Transport = { fetch: bridgeFetch, mint: mintTokens }
