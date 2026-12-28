import { useQuery } from '@tanstack/react-query'
import { useNavigate, useSearch } from '@tanstack/react-router'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import type { Video } from '@capytube/core'
import { details, search } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useLanguage, useT } from '../../i18n'
import { Icon } from '../../ui/Icon'
import { links } from '../../ui/links'
import { Message } from '../../ui/Message'
import { SubscribeButton } from '../../ui/SubscribeButton'
import { useFiltered } from '../../ui/Cards'
import { useLibrary } from '../../library/store'
import { useSettings } from '../../settings/store'
import { Comments } from './Comments'
import { VideoRating } from './Rating'
import { Player } from './Player'

/**
 * Shorts, one at a time: a tall player in the middle, the wheel or ↑ ↓ for the next one, who made
 * it and its comments beside it. A finger swipes from one to the next. Shorts play round and round.
 */
export function ShortsPage() {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const language = useLanguage()
  const { v } = useSearch({ from: '/shorts' })
  const feed = useFeed({ queryKey: ['shorts', language], first: () => search(yt, language === 'vi' ? '#shorts việt nam' : '#shorts'), staleTime: 10 * 60_000 })
  const found = useFiltered(feed.items, true)
  const ids = useMemo(() => {
    const shorts = found.filter((item): item is Video => item.kind === 'video' && Boolean(item.isShort)).map((s) => s.id)
    return v && !shorts.includes(v) ? [v, ...shorts] : shorts
  }, [found, v])
  const index = Math.max(0, v ? ids.indexOf(v) : 0)
  const current = ids[index]
  const [showComments, setShowComments] = useState(false)

  const go = useCallback((step: number) => {
    const to = ids[index + step]
    if (to) void navigate({ to: '/shorts', search: { v: to }, replace: true })
    if (index + step >= ids.length - 3 && feed.hasNextPage && !feed.isFetchingNextPage) void feed.fetchNextPage()
  }, [ids, index, navigate, feed])

  // The wheel moves one Short at a time; a fast flick is one step, not ten.
  const lastWheel = useRef(0)
  useEffect(() => {
    const keys = (e: KeyboardEvent) => {
      if ((e.target as HTMLElement).closest('input, textarea')) return
      if (e.key === 'ArrowDown') { e.preventDefault(); go(1) } else if (e.key === 'ArrowUp') { e.preventDefault(); go(-1) }
    }
    window.addEventListener('keydown', keys)
    return () => window.removeEventListener('keydown', keys)
  }, [go])
  const wheel = (e: React.WheelEvent) => {
    if (Math.abs(e.deltaY) < 20 || Date.now() - lastWheel.current < 600) return
    lastWheel.current = Date.now()
    go(e.deltaY > 0 ? 1 : -1)
  }

  const touched = useRef<number | null>(null)
  const swipe = {
    onTouchStart: (e: React.TouchEvent) => { touched.current = (e.target as Element).closest('[role=slider], [role=menu]') ? null : e.touches[0]!.clientY },
    onTouchEnd: (e: React.TouchEvent) => {
      const moved = touched.current === null ? 0 : touched.current - e.changedTouches[0]!.clientY
      if (Math.abs(moved) > 60) go(moved > 0 ? 1 : -1)
    },
  }

  if (feed.failed && !current) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  if (!current) return <div className="skeleton mx-auto aspect-[9/16] h-[calc(100dvh-104px)] rounded-2xl" />
  return (
    // Three columns, the outer two equal, so the Short sits in the very middle of the window.
    <div className="grid h-[calc(100dvh-104px)] grid-cols-[minmax(0,1fr)_minmax(0,250px)] gap-6 desk:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)]" onWheel={showComments ? undefined : wheel}>
      <div className="max-desk:hidden" />
      {/* Its width comes from the window's height: a grid sizes columns before rows, so h-full alone would not hold. */}
      <div {...swipe} className="h-full w-[min(100%,calc((100dvh-104px)*9/16))] touch-none justify-self-end desk:w-[calc((100dvh-104px)*9/16)]">
        <Player key={current} videoId={current} chapters={[]} theatre={false} onTheatre={() => undefined} short />
      </div>
      <div className="flex min-h-0 w-full max-w-[380px] flex-col gap-4">
        <div className="flex flex-col gap-2">
          <button onClick={() => go(-1)} disabled={index === 0} aria-label={t('previous')} className="glass-bar press grid size-10 place-items-center rounded-lg disabled:opacity-35"><Icon name="up" /></button>
          <button onClick={() => go(1)} disabled={index >= ids.length - 1} aria-label={t('nextVideo')} className="glass-bar press grid size-10 place-items-center rounded-lg disabled:opacity-35"><Icon name="up" className="rotate-180" /></button>
        </div>
        <ShortInfo id={current} comments={showComments} onComments={() => setShowComments(!showComments)} />
      </div>
    </div>
  )
}

function ShortInfo({ id, comments, onComments }: { id: string; comments: boolean; onComments(): void }) {
  const t = useT()
  const yt = useYouTube()
  const incognito = useSettings((s) => s.incognito)
  const watched = useLibrary((s) => s.watched)
  const info = useQuery({ queryKey: ['video', id, undefined], queryFn: () => details(yt, id) })
  const d = info.data
  useEffect(() => { if (d && !incognito) watched({ ...d.video, isShort: true }) }, [d, watched, incognito])
  if (!d) return <div className="flex flex-col gap-3"><div className="skeleton h-5 w-4/5 rounded-full" /><div className="skeleton h-10 w-48 rounded-full" /></div>
  return (
    <div className="flex min-h-0 flex-1 flex-col gap-4">
      <h1 className="text-[17px] font-bold leading-snug">{d.video.title}</h1>
      <div className="flex items-center gap-3">
        <a href={d.video.channel.id ? links.channel(d.video.channel.id) : undefined} className="flex min-w-0 items-center gap-2.5">
          {d.video.channel.avatar && <img src={d.video.channel.avatar} alt="" className="size-9 rounded-full bg-fill" />}
          <span className="truncate text-[14px] font-semibold">{d.video.channel.name}</span>
        </a>
        {d.video.channel.id && <SubscribeButton channel={{ id: d.video.channel.id, name: d.video.channel.name, avatar: d.video.channel.avatar }} />}
      </div>
      <div className="flex gap-2">
        <VideoRating details={d} />
        <button onClick={onComments} aria-pressed={comments} className="btn">
          <Icon name="comment" size={16} className={comments ? 'text-accent' : ''} />{t('comments')}
        </button>
      </div>
      {comments && <div className="quiet-scroll -mr-2 min-h-0 flex-1 overflow-y-auto pr-2"><Comments key={id} videoId={id} /></div>}
    </div>
  )
}
