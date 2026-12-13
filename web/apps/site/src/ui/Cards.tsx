import { useEffect, useMemo, useRef, useState } from 'react'
import { allows, clock, plain, type Channel, type FeedItem, type Playlist, type Video } from '@capytube/core'
import { links } from './links'
import { useT } from '../i18n'
import { Icon } from './Icon'
import { useSettings } from '../settings/store'
import { useLibrary } from '../library/store'

/**
 * How a list is laid out: [grid] cards for Home, [rows] with a large picture on the left for search
 * results, [compact] small rows for the column beside the player.
 */
export type Layout = 'grid' | 'rows' | 'compact'

const thumbWidth: Record<Layout, string> = { grid: 'w-full', rows: 'w-[360px] shrink-0', compact: 'w-[168px] shrink-0' }

function Badge({ children, tone = 'dark' }: { children: React.ReactNode; tone?: 'dark' | 'live' }) {
  return (
    <span className={`absolute bottom-1.5 right-1.5 rounded-[5px] px-1 py-px text-[12px] font-semibold tabular-nums text-white ${tone === 'live' ? 'bg-red-600' : 'bg-black/75'}`}>
      {children}
    </span>
  )
}

/** "355K" becomes "355K views"; text YouTube already worded ("4.5K watching") stays as it is. */
export function useViews() {
  const t = useT()
  return (views?: string) => (views && /^[\d.,\s]+[KMBkmb]?$/.test(views.trim()) ? t('views', views.trim()) : views)
}

function Thumb({ src, layout, children }: { src?: string; layout: Layout; children?: React.ReactNode }) {
  return (
    <div className={`thumb relative aspect-video overflow-hidden bg-fill ${layout === 'compact' ? 'rounded-lg' : 'rounded-xl'} ${thumbWidth[layout]}`}>
      {src && <img src={src} alt="" loading="lazy" decoding="async" className="size-full object-cover" />}
      {children}
    </div>
  )
}

export function VideoCard({ video, list, layout = 'grid', active }: { video: Video; list?: string; layout?: Layout; active?: boolean }) {
  const t = useT()
  const views = useViews()
  const meta = [views(video.views), video.published].filter(Boolean).join(' · ')
  const avatar = video.channel.avatar && <img src={video.channel.avatar} alt="" loading="lazy" className={`shrink-0 rounded-full bg-fill ${layout === 'rows' ? 'size-6' : 'size-9'}`} />
  const href = video.isShort && !list ? links.short(video.id) : links.watch(video.id, list)
  const badge = video.isLive ? <Badge tone="live">{t('live')}</Badge> : video.duration > 0 ? <Badge>{clock(video.duration)}</Badge> : video.isShort ? <Badge>{t('short')}</Badge> : null

  if (layout === 'grid') {
    return (
      <div className="group/card relative">
        <a href={href} className="card flex flex-col gap-3">
          <Thumb src={video.thumbnail} layout={layout}>{badge}</Thumb>
          <div className="flex gap-3 pr-7">
            {avatar}
            <div className="min-w-0">
              <h3 className="line-clamp-2 text-[15px] font-semibold leading-[1.35]">{video.title}</h3>
              <p className="mt-1 truncate text-[13px] text-muted">{video.channel.name}</p>
              {meta && <p className="truncate text-[13px] text-muted">{meta}</p>}
            </div>
          </div>
        </a>
        <VideoMenu video={video} className="absolute right-0 top-[calc(56.25%+10px)]" />
      </div>
    )
  }
  return (
    <div className="group/card relative">
    <a href={href} className={`card flex pr-8 ${layout === 'rows' ? 'gap-4' : 'gap-2.5'} ${active ? 'rounded-xl bg-fill' : ''}`}>
      <Thumb src={video.thumbnail} layout={layout}>{badge}</Thumb>
      <div className="min-w-0 flex-1">
        <h3 className={`line-clamp-2 font-semibold leading-[1.35] ${layout === 'rows' ? 'text-[18px] font-medium' : 'text-[14px]'}`}>{video.title}</h3>
        {layout === 'rows' ? (
          <>
            {meta && <p className="mt-1 text-[12.5px] text-muted">{meta}</p>}
            <p className="mt-3 flex items-center gap-2 text-[12.5px] text-muted">{avatar}{video.channel.name}</p>
          </>
        ) : (
          <>
            <p className="mt-1 truncate text-[12.5px] text-muted">{video.channel.name}</p>
            {meta && <p className="truncate text-[12.5px] text-muted">{meta}</p>}
          </>
        )}
      </div>
    </a>
    <VideoMenu video={video} className="absolute right-0 top-0" />
    </div>
  )
}

/** The ⋯ beside a video: save it for later, or never see its channel again. */
function VideoMenu({ video, className = '' }: { video: Video; className?: string }) {
  const t = useT()
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLDivElement>(null)
  const saved = useLibrary((s) => s.watchLater.some((v) => v.id === video.id))
  const toggleSaved = useLibrary((s) => s.toggleWatchLater)
  const { blockedChannels, update } = useSettings()
  useEffect(() => {
    if (!open) return
    const close = (e: PointerEvent) => !box.current?.contains(e.target as Node) && setOpen(false)
    window.addEventListener('pointerdown', close)
    return () => window.removeEventListener('pointerdown', close)
  }, [open])
  const item = 'flex w-full items-center gap-3 rounded-xl px-3 py-2 text-left text-[14px] hover:bg-fill'
  return (
    <div ref={box} className={className}>
      <button onClick={() => setOpen(!open)} aria-label={t('more')} aria-expanded={open}
        className={`press grid size-8 place-items-center rounded-full text-muted hover:bg-fill hover:text-fg ${open ? 'opacity-100' : 'opacity-0 group-hover/card:opacity-100 focus-visible:opacity-100'}`}>
        <Icon name="more" size={18} solid />
      </button>
      {open && (
        <div role="menu" className="glass-strong absolute right-0 top-9 z-30 w-60 rounded-2xl p-1.5">
          <button role="menuitem" className={item} onClick={() => { toggleSaved(video); setOpen(false) }}>
            <Icon name="bookmark" size={18} solid={saved} />{t(saved ? 'removeWatchLater' : 'saveWatchLater')}
          </button>
          <button role="menuitem" className={item} onClick={() => { void navigator.clipboard.writeText(`https://youtu.be/${video.id}`); setOpen(false) }}>
            <Icon name="share" size={18} />{t('copyLink')}
          </button>
          {video.channel.id && (
            <button role="menuitem" className={item} onClick={() => {
              update({ blockedChannels: [...blockedChannels.filter((c) => c.id !== video.channel.id), { id: video.channel.id!, name: video.channel.name }] })
              setOpen(false)
            }}>
              <Icon name="block" size={18} />{t('blockChannel')}
            </button>
          )}
        </div>
      )}
    </div>
  )
}

export function ChannelCard({ channel, layout = 'grid' }: { channel: Channel; layout?: Layout }) {
  const t = useT()
  const subscribers = channel.subscribers && (/\d/.test(channel.subscribers) && !/sub|đăng/i.test(channel.subscribers) ? t('subscribers', channel.subscribers) : channel.subscribers)
  if (layout === 'rows') {
    return (
      <a href={links.channel(channel.id)} className="card flex items-center gap-4">
        <span className="grid w-[360px] shrink-0 place-items-center"><img src={channel.avatar} alt="" loading="lazy" className="size-[136px] rounded-full bg-fill" /></span>
        <span className="min-w-0">
          <h3 className="truncate text-[18px] font-medium">{channel.name}</h3>
          {subscribers && <p className="mt-1 text-[12.5px] text-muted">{subscribers}</p>}
        </span>
      </a>
    )
  }
  return (
    <a href={links.channel(channel.id)} className="card flex items-center gap-4">
      <img src={channel.avatar} alt="" loading="lazy" className="size-16 rounded-full bg-fill" />
      <div className="min-w-0">
        <h3 className="truncate text-[15px] font-semibold">{channel.name}</h3>
        {subscribers && <p className="text-[13px] text-muted">{subscribers}</p>}
      </div>
    </a>
  )
}

export function PlaylistCard({ playlist, layout = 'grid' }: { playlist: Playlist; layout?: Layout }) {
  const href = playlist.seed ? links.watch(playlist.seed, playlist.id) : links.playlist(playlist.id)
  return (
    <a href={href} className={`card flex ${layout === 'grid' ? 'flex-col gap-3' : layout === 'rows' ? 'gap-4' : 'gap-2.5'}`}>
      <Thumb src={playlist.thumbnail} layout={layout}>{playlist.count && <Badge>{playlist.count}</Badge>}</Thumb>
      <div className="min-w-0">
        <h3 className={`line-clamp-2 leading-[1.35] ${layout === 'rows' ? 'text-[18px] font-medium' : layout === 'compact' ? 'text-[14px] font-semibold' : 'text-[15px] font-semibold'}`}>{playlist.title}</h3>
        {playlist.channel?.name && <p className="mt-1 truncate text-[12.5px] text-muted">{playlist.channel.name}</p>}
      </div>
    </a>
  )
}

export function FeedCard({ item, layout, list }: { item: FeedItem; layout?: Layout; list?: string }) {
  switch (item.kind) {
    case 'video': return <VideoCard video={item} layout={layout} list={list} />
    case 'channel': return <ChannelCard channel={item} layout={layout} />
    case 'playlist': return <PlaylistCard playlist={item} layout={layout} />
  }
}

const keyOf = (item: FeedItem) => `${item.kind}:${item.id}`

/** YouTube sometimes lists the same video twice (often across pages); each shows once. */
const unique = (items: FeedItem[]) => {
  const seen = new Set<string>()
  return items.filter((item) => !seen.has(keyOf(item)) && Boolean(seen.add(keyOf(item))))
}

/**
 * The viewer's filter (blocked channels and words; Shorts and watched videos when asked) over a
 * list. [browsing]: a page opened on purpose (a channel, a playlist, the library) keeps Shorts and
 * watched videos.
 */
export function useFiltered(items: FeedItem[], browsing = false) {
  const { blockedChannels, blockedWords, hideShorts, hideWatched } = useSettings()
  const history = useLibrary((s) => s.history)
  return useMemo(() => {
    const filter = {
      channels: new Set(blockedChannels.map((c) => c.id)),
      words: blockedWords.map(plain).filter(Boolean),
      hideShorts,
      watched: new Set(hideWatched ? history.map((v) => v.id) : []),
    }
    return unique(items).filter((item) => allows(filter, item, browsing))
  }, [items, browsing, blockedChannels, blockedWords, hideShorts, hideWatched, history])
}

/** Videos, channels and playlists in a grid that fills the width. */
export function FeedGrid({ items, browsing }: { items: FeedItem[]; browsing?: boolean }) {
  const shown = useFiltered(items, browsing)
  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(260px,1fr))] gap-x-4 gap-y-10">
      {shown.map((item, i) => <Rise key={keyOf(item)} index={i}><FeedCard item={item} /></Rise>)}
    </div>
  )
}

/** Cards rise in one after another as they arrive (also the ones a longer scroll brings). */
function Rise({ index, children }: { index: number; children: React.ReactNode }) {
  return <div className="rise" style={{ '--i': index % 12 } as React.CSSProperties}>{children}</div>
}

/** The same, one under another: [rows] for search results, [compact] beside the player. */
export function FeedList({ items, layout, browsing, list }: { items: FeedItem[]; layout: Exclude<Layout, 'grid'>; browsing?: boolean; list?: string }) {
  const shown = useFiltered(items, browsing)
  return (
    <div className={`flex flex-col ${layout === 'rows' ? 'gap-4' : 'gap-2'}`}>
      {shown.map((item, i) => <Rise key={keyOf(item)} index={i}><FeedCard item={item} layout={layout} list={list} /></Rise>)}
    </div>
  )
}
