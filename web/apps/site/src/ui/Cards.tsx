import { useEffect, useId, useMemo, useRef, useState } from 'react'
import { allows, clock, plain, type Channel, type FeedItem, type Playlist, type Video } from '@capytube/core'
import { links } from './links'
import { useT } from '../i18n'
import { Icon } from './Icon'
import { useSettings } from '../settings/store'
import { useLibrary } from '../library/store'
import { usePositions } from '../library/positions'

/**
 * How a list is laid out: [grid] cards for Home, [rows] with a large picture on the left for search
 * results, [compact] small rows for the column beside the player.
 */
export type Layout = 'grid' | 'rows' | 'compact'

const thumbWidth: Record<Layout, string> = { grid: 'w-full', rows: 'w-[360px] shrink-0', compact: 'w-[168px] shrink-0' }

function Badge({ children, tone = 'dark' }: { children: React.ReactNode; tone?: 'dark' | 'live' }) {
  return (
    <span className={`absolute bottom-1.5 right-1.5 rounded-[4px] px-1 py-px text-[11.5px] font-semibold tabular-nums text-white ${tone === 'live' ? 'bg-red-600' : 'bg-black/70'}`}>
      {children}
    </span>
  )
}

/** "355K" becomes "355K views"; text YouTube already worded ("4.5K watching") stays as it is. */
export function useViews() {
  const t = useT()
  return (views?: string) => (views && /^[\d.,\s]+[KMBkmb]?$/.test(views.trim()) ? t('views', views.trim()) : views)
}

/** How far this video was watched, as a line at the foot of its picture. */
function Progress({ id }: { id: string }) {
  const position = usePositions((s) => s.videos[id])
  if (!position || position.at < 10) return null
  return <span className="absolute inset-x-0 bottom-0 h-[3px] bg-black/45"><span className="block h-full bg-[var(--tangerine)]" style={{ width: `${Math.min(100, (position.at / position.of) * 100)}%` }} /></span>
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
  const avatar = video.channel.avatar && <img src={video.channel.avatar} alt="" loading="lazy" className={`shrink-0 rounded-full bg-fill ${layout === 'rows' ? 'size-6' : 'size-8'}`} />
  const href = video.isShort && !list ? links.short(video.id) : links.watch(video.id, list)
  const badge = video.isLive ? <Badge tone="live">{t('live')}</Badge> : video.duration > 0 ? <Badge>{clock(video.duration)}</Badge> : video.isShort ? <Badge>{t('short')}</Badge> : null

  if (layout === 'grid') {
    return (
      <div className="group/card relative">
        <a href={href} className="card flex flex-col gap-2.5">
          <Thumb src={video.thumbnail} layout={layout}>{badge}<Progress id={video.id} /></Thumb>
          <div className="flex gap-3 pr-7">
            {avatar}
            <div className="min-w-0">
              <h3 className="line-clamp-2 text-[14.5px] font-semibold leading-[1.35]">{video.title}</h3>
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
      <Thumb src={video.thumbnail} layout={layout}>{badge}<Progress id={video.id} /></Thumb>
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

/**
 * The ⋯ beside a video: save it for later, or never see its channel again. The menu is a popover,
 * so it lies over every card and closes by itself.
 */
function VideoMenu({ video, className = '' }: { video: Video; className?: string }) {
  const t = useT()
  const id = useId()
  const [open, setOpen] = useState(false)
  const button = useRef<HTMLButtonElement>(null)
  const menu = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (!open) return
    // It is placed in the window, not on the card, so it leaves when the card moves.
    const close = () => menu.current?.hidePopover()
    window.addEventListener('scroll', close, { capture: true, once: true, passive: true })
    return () => window.removeEventListener('scroll', close, { capture: true })
  }, [open])
  const place = () => {
    const box = button.current!.getBoundingClientRect()
    const up = box.bottom + 130 > window.innerHeight
    Object.assign(menu.current!.style, {
      left: `${Math.max(8, box.right - 232)}px`, top: up ? 'auto' : `${box.bottom + 4}px`, bottom: up ? `${window.innerHeight - box.top + 4}px` : 'auto',
      transformOrigin: up ? 'bottom right' : 'top right',
    })
  }
  return (
    <div className={className}>
      <button ref={button} popoverTarget={id} aria-label={t('more')} aria-expanded={open}
        className={`press grid size-7 place-items-center rounded-md text-muted hover:bg-fill hover:text-fg ${open ? 'bg-fill' : 'opacity-0 group-hover/card:opacity-100 focus-visible:opacity-100'}`}>
        <Icon name="more" size={17} solid />
      </button>
      <div ref={menu} id={id} popover="auto" role="menu" onBeforeToggle={(e) => { if (e.newState === 'open') { place(); setOpen(true) } }} onToggle={(e) => setOpen(e.newState === 'open')}
        onClick={() => menu.current?.hidePopover()} className="glass-float pop-in fixed inset-auto m-0 w-58 rounded-2xl p-1.5 text-fg">
        {open && <VideoMenuRows video={video} />}
      </div>
    </div>
  )
}

function VideoMenuRows({ video }: { video: Video }) {
  const t = useT()
  const saved = useLibrary((s) => s.watchLater.some((v) => v.id === video.id))
  const { id, name } = video.channel
  const block = () => {
    const { blockedChannels, update } = useSettings.getState()
    update({ blockedChannels: [...blockedChannels.filter((c) => c.id !== id), { id: id!, name }] })
  }
  return (
    <>
      <button role="menuitem" className="menu-row" onClick={() => useLibrary.getState().toggleWatchLater(video)}>
        <Icon name="bookmark" size={16} solid={saved} />{t(saved ? 'removeWatchLater' : 'saveWatchLater')}
      </button>
      <button role="menuitem" className="menu-row" onClick={() => void navigator.clipboard.writeText(`https://youtu.be/${video.id}`)}>
        <Icon name="share" size={16} />{t('copyLink')}
      </button>
      {id && <button role="menuitem" className="menu-row" onClick={block}><Icon name="block" size={16} />{t('blockChannel')}</button>}
    </>
  )
}

/** A Short standing up, as it was filmed. */
export function ShortCard({ video }: { video: Video }) {
  const views = useViews()(video.views)
  return (
    <a href={links.short(video.id)} className="card flex flex-col gap-2.5">
      <div className="thumb relative aspect-[9/16] overflow-hidden rounded-xl bg-fill">
        <img src={video.thumbnail} alt="" loading="lazy" decoding="async" className="size-full object-cover" />
      </div>
      <div>
        <h3 className="line-clamp-2 text-[14px] font-semibold leading-[1.35]">{video.title}</h3>
        {views && <p className="mt-0.5 truncate text-[13px] text-muted">{views}</p>}
      </div>
    </a>
  )
}

/** "270K" becomes "270K subscribers"; text YouTube already worded stays as it is. */
export function useSubscribers() {
  const t = useT()
  return (count?: string) => (count && /\d/.test(count) && !/sub|đăng|video/i.test(count) ? t('subscribers', count) : count)
}

export function ChannelCard({ channel, layout = 'grid' }: { channel: Channel; layout?: Layout }) {
  const subscribers = useSubscribers()(channel.subscribers)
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

const NONE: Video[] = []

export const keyOf = (item: FeedItem) => `${item.kind}:${item.id}`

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
  const blockedChannels = useSettings((s) => s.blockedChannels)
  const blockedWords = useSettings((s) => s.blockedWords)
  const hideShorts = useSettings((s) => s.hideShorts)
  const hideWatched = useSettings((s) => s.hideWatched)
  // The history changes with every video opened; it only matters here when watched ones are hidden.
  const history = useLibrary((s) => (s.history.length && hideWatched ? s.history : NONE))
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

/** Nothing but Shorts: they are shown standing. */
export const allShorts = (items: FeedItem[]): items is Video[] => items.length > 0 && items.every((item) => item.kind === 'video' && item.isShort)

/** Videos, channels and playlists in a grid that fills the width. */
export function FeedGrid({ items, browsing }: { items: FeedItem[]; browsing?: boolean }) {
  const shown = useFiltered(items, browsing)
  if (allShorts(shown)) {
    return (
      <div className="grid grid-cols-[repeat(auto-fill,minmax(180px,1fr))] gap-x-4 gap-y-7">
        {shown.map((video) => <div key={video.id} className="lazy [contain-intrinsic-size:auto_390px]"><ShortCard video={video} /></div>)}
      </div>
    )
  }
  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(260px,1fr))] gap-x-5 gap-y-9">
      {shown.map((item) => <div key={keyOf(item)} className="lazy [contain-intrinsic-size:auto_270px]"><FeedCard item={item} /></div>)}
    </div>
  )
}

/** The same, one under another: [rows] for search results, [compact] beside the player. */
export function FeedList({ items, layout, browsing, list }: { items: FeedItem[]; layout: Exclude<Layout, 'grid'>; browsing?: boolean; list?: string }) {
  const shown = useFiltered(items, browsing)
  return (
    <div className={`flex flex-col ${layout === 'rows' ? 'gap-4' : 'gap-2'}`}>
      {shown.map((item) => <div key={keyOf(item)} className={`lazy ${layout === 'rows' ? '[contain-intrinsic-size:auto_203px]' : '[contain-intrinsic-size:auto_95px]'}`}><FeedCard item={item} layout={layout} list={list} /></div>)}
    </div>
  )
}
