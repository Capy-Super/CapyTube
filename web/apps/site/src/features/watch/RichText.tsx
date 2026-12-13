import { Fragment } from 'react'
import { seconds } from '@capytube/core'
import { links } from '../../ui/links'

const PIECES = /(https?:\/\/[^\s]+|\b(?:\d{1,2}:)?\d{1,2}:\d{2}\b|#[\p{L}\d_]+)/gu

/** Ask the player on this page to jump to [at] seconds. */
export const seekTo = (at: number) => window.dispatchEvent(new CustomEvent('capytube-seek', { detail: at }))

/** A YouTube address as a page of this app, when it is one. */
function inside(url: string): string | undefined {
  try {
    const u = new URL(url)
    if (u.hostname === 'youtu.be') return links.watch(u.pathname.slice(1))
    if (!/(^|\.)youtube\.com$/.test(u.hostname)) return undefined
    if (u.pathname === '/watch' && u.searchParams.get('v')) return links.watch(u.searchParams.get('v')!, u.searchParams.get('list') ?? undefined)
    if (u.pathname.startsWith('/shorts/')) return links.short(u.pathname.split('/')[2]!)
    if (u.pathname === '/playlist' && u.searchParams.get('list')) return links.playlist(u.searchParams.get('list')!)
    if (u.pathname.startsWith('/channel/')) return links.channel(u.pathname.split('/')[2]!)
  } catch { /* not an address */ }
  return undefined
}

/** Text from YouTube with its times, links and hashtags made live, as on YouTube. */
export function RichText({ text }: { text: string }) {
  return text.split(PIECES).map((piece, i) => {
    if (i % 2 === 0) return <Fragment key={i}>{piece}</Fragment>
    const live = 'font-medium text-accent hover:underline'
    if (piece.startsWith('#')) return <a key={i} href={links.search(piece)} className={live}>{piece}</a>
    if (piece.startsWith('http')) {
      const own = inside(piece)
      return <a key={i} href={own ?? piece} target={own ? undefined : '_blank'} rel="noreferrer" className={`${live} break-all`}>{piece}</a>
    }
    return <button key={i} onClick={() => seekTo(seconds(piece))} className={live}>{piece}</button>
  })
}
