import { useQuery } from '@tanstack/react-query'
import { useNavigate, useRouter, useSearch } from '@tanstack/react-router'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { clock, type Chapter, type Queue, type Video, type VideoDetails } from '@capytube/core'
import { details, dislikes } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { links } from '../../ui/links'
import { useLanguage, useT } from '../../i18n'
import { FeedList, useViews } from '../../ui/Cards'
import { motion } from 'motion/react'
import { VideoListSkeleton } from '../../ui/Skeleton'
import { Icon } from '../../ui/Icon'
import { Player } from './Player'
import { useLibrary } from '../../library/store'
import { resumeAt, usePositions } from '../../library/positions'
import { useSettings } from '../../settings/store'
import { SubscribeButton } from '../../ui/SubscribeButton'
import { Comments } from './Comments'
import { RichText, seekTo } from '../../ui/RichText'

/**
 * The watch page. Side by side, the player column stays put while the list on the right scrolls
 * with the page; the player column scrolls on its own (description, comments) when the pointer is
 * over it. In theatre mode the video takes the whole width and everything flows below it.
 */
export function WatchPage() {
  const t = useT()
  const navigate = useNavigate()
  const { v, list, t: start } = useSearch({ from: '/watch' })
  const yt = useYouTube()
  const autoplay = useSettings((s) => s.autoplay)
  const hideComments = useSettings((s) => s.hideComments)
  const hideRelated = useSettings((s) => s.hideRelated)
  const incognito = useSettings((s) => s.incognito)
  const info = useQuery({ queryKey: ['video', v, list], queryFn: () => details(yt, v, list), enabled: v.length > 0 })
  // History, on this computer only, unless history is paused.
  const watched = useLibrary((s) => s.watched)
  const video = info.data?.video
  useEffect(() => { if (video && !incognito) watched(video) }, [video, watched, incognito])
  // Theatre mode: the video takes the whole width, "Up next" moves below it.
  const [theatre, setTheatre] = useState(() => localStorage.getItem('capytube-theatre') === '1')
  const toggleTheatre = useCallback(() => setTheatre((on) => {
    localStorage.setItem('capytube-theatre', on ? '0' : '1')
    return !on
  }), [])

  // Next: the following video of the list being played, else YouTube's own pick when autoplay is on.
  const queue = info.data?.queue
  const fromQueue = queue?.videos[queue.index + 1]
  const pick = info.data?.autoplay
  const next: Video | undefined = fromQueue ?? (autoplay && pick
    ? info.data?.related.find((item): item is Video => item.kind === 'video' && item.id === pick) ?? info.data?.related.find((item): item is Video => item.kind === 'video' && !item.isLive)
    : undefined)
  const playNext = useCallback(() => {
    if (next) void navigate({ to: '/watch', search: { v: next.id, list: fromQueue ? queue?.id : undefined } })
  }, [navigate, next, fromQueue, queue?.id])

  // Read once for each video: the place it was left, unless the link names a time.
  const left = useMemo(() => (start === undefined ? resumeAt(usePositions.getState().videos[v]) : undefined), [v, start])

  // Another video starts at its picture, not down in the comments where the last one was left.
  const column = useRef<HTMLDivElement>(null)
  // (After the router has put scrolling back: it carries this column's over from page to page.)
  const router = useRouter()
  useEffect(() => router.subscribe('onRendered', () => column.current?.scrollTo(0, 0)), [router])

  const wide = !hideRelated || Boolean(queue)
  // One tree for both layouts, so switching to theatre never starts the player again; the
  // player's box glides to its new size (motion layout), the rest settles in after it.
  const glide = { type: 'spring', stiffness: 300, damping: 34, mass: 0.9 } as const
  return (
    <>
    {/* The video's own colours, far out of focus, behind the page and its glass. */}
    {v && <img key={v} src={`https://i.ytimg.com/vi/${v}/mqdefault.jpg`} alt="" className="ambient pointer-events-none fixed inset-0 -z-1 size-full object-cover" />}
    <div className={`mx-auto grid max-w-[1760px] gap-x-6 gap-y-5 ${wide ? 'grid-cols-[minmax(0,1fr)_402px]' : 'max-w-[1280px]'}`}>
      {/* Side by side: pinned under the top bar, with its own scroll for the description and
          comments. In theatre its children join the page's grid instead (display: contents). */}
      <div ref={column} className={theatre ? 'contents' : 'quiet-scroll sticky top-[76px] flex h-[calc(100dvh-76px)] min-w-0 flex-col gap-5 self-start overflow-y-auto pb-10 pr-2 *:shrink-0'}>
        <motion.div layout transition={glide} className={theatre ? `${wide ? 'col-span-2' : ''} mx-auto w-full max-w-[calc((100dvh-100px)*16/9)]` : 'w-full'}>
          <Player videoId={v} about={video} start={start ?? left} resumed={left !== undefined} storyboard={info.data?.storyboard} chapters={info.data?.chapters ?? []} theatre={theatre} onTheatre={toggleTheatre} next={next} onNext={next ? playNext : undefined} />
        </motion.div>
        <motion.div layout="position" transition={glide} className="min-w-0">{info.data ? <About details={info.data} /> : <AboutSkeleton />}</motion.div>
        {!hideComments && v && <motion.div layout="position" transition={glide} className={`min-w-0 ${theatre ? 'pb-10' : ''}`}><Comments key={v} videoId={v} /></motion.div>}
      </div>
      {wide && (
        <motion.aside layout="position" transition={glide} aria-label={t('related')}
          className={`flex min-w-0 flex-col gap-4 pb-10 ${theatre ? 'col-start-2 row-span-2 row-start-2' : ''}`}>
          {queue && <QueuePanel queue={queue} current={v} />}
          {!hideRelated && (info.data ? <FeedList items={info.data.related} layout="compact" /> : <VideoListSkeleton small count={10} />)}
        </motion.aside>
      )}
    </div>
    </>
  )
}

/** The playlist or Mix being played: its name, where we are, and every video in it. */
function QueuePanel({ queue, current }: { queue: Queue; current: string }) {
  const t = useT()
  const list = useRef<HTMLOListElement>(null)
  useEffect(() => {
    list.current?.querySelector('[aria-current=true]')?.scrollIntoView({ block: 'center' })
  }, [current])
  return (
    <section className="overflow-hidden rounded-3xl border border-line bg-card">
      <header className="border-b border-line px-4 py-3">
        <h2 className="line-clamp-2 text-[16px] font-bold leading-snug">{queue.title}</h2>
        <p className="mt-0.5 text-[12.5px] text-muted">{[queue.author, `${queue.index + 1} / ${queue.videos.length}`].filter(Boolean).join(' · ')}</p>
      </header>
      <ol ref={list} className="quiet-scroll max-h-[400px] overflow-y-auto p-1.5">
        {queue.videos.map((video, i) => {
          const here = video.id === current
          return (
            <li key={`${video.id}:${i}`} aria-current={here}>
              <a href={links.watch(video.id, queue.id)} className={`flex items-center gap-2.5 rounded-lg p-1.5 ${here ? 'bg-fill' : 'hover:bg-fill'}`}>
                <span className="w-5 shrink-0 text-center text-[12px] text-muted">{here ? <Icon name="play" solid size={12} className="mx-auto text-accent" /> : i + 1}</span>
                <span className="relative w-[100px] shrink-0 overflow-hidden rounded-lg">
                  <img src={video.thumbnail} alt="" loading="lazy" className="aspect-video w-full bg-fill object-cover" />
                  {video.duration > 0 && <span className="absolute bottom-1 right-1 rounded bg-black/75 px-1 text-[11px] font-semibold text-white">{clock(video.duration)}</span>}
                </span>
                <span className="min-w-0">
                  <span className={`line-clamp-2 text-[13.5px] font-semibold leading-snug`}>{video.title}</span>
                  <span className="block truncate text-[12px] text-muted">{video.channel.name}</span>
                </span>
              </a>
            </li>
          )
        })}
      </ol>
      {queue.videos.length === 0 && <p className="p-4 text-[13px] text-muted">{t('nothingHere')}</p>}
    </section>
  )
}

function About({ details: d }: { details: VideoDetails }) {
  const t = useT()
  const language = useLanguage()
  const [open, setOpen] = useState(false)
  const [copied, setCopied] = useState(false)
  const views = useViews()
  const showDislikes = useSettings((s) => s.dislikes)
  const { data: against } = useQuery({ queryKey: ['dislikes', d.video.id], queryFn: () => dislikes(d.video.id), enabled: showDislikes, staleTime: 10 * 60_000, retry: false })
  const saved = useLibrary((s) => s.watchLater.some((v) => v.id === d.video.id))
  const toggleSaved = useLibrary((s) => s.toggleWatchLater)
  const share = () => void navigator.clipboard.writeText(`https://youtu.be/${d.video.id}`).then(() => {
    setCopied(true)
    setTimeout(() => setCopied(false), 1800)
  })
  const count = (n: number) => new Intl.NumberFormat(language, { notation: 'compact', maximumFractionDigits: 1 }).format(n)
  const meta = [views(d.video.views), d.video.published].filter(Boolean).join(' · ')
  const pill = 'btn'
  return (
    <section className="flex flex-col gap-3">
      <h1 className="font-display text-[20px] font-bold leading-snug tracking-tight">{d.video.title}</h1>
      <div className="flex items-center gap-3">
        <a href={d.video.channel.id ? links.channel(d.video.channel.id) : undefined} className="press flex min-w-0 items-center gap-3">
          {d.video.channel.avatar && <img src={d.video.channel.avatar} alt="" className="size-10 rounded-full bg-fill" />}
          <span className="min-w-0">
            <span className="block truncate text-[15px] font-semibold">{d.video.channel.name}</span>
            {d.subscribers && <span className="block text-[12px] text-muted">{d.subscribers}</span>}
          </span>
        </a>
        {d.video.channel.id && <SubscribeButton channel={{ id: d.video.channel.id, name: d.video.channel.name, avatar: d.video.channel.avatar }} />}
        <div className="ml-auto flex shrink-0 gap-2">
          {(d.likes || against !== undefined) && (
            <span className="btn pointer-events-auto gap-0 px-0 hover:bg-[var(--control)] active:scale-100" title={showDislikes ? t('dislikesAbout') : undefined}>
              {d.likes && <span className="flex items-center gap-1.5 px-3"><Icon name="like" size={16} />{count(Number(d.likes))}</span>}
              {showDislikes && against !== undefined && <span className="flex items-center gap-2 border-l border-line px-3"><Icon name="dislike" size={16} />{count(against)}</span>}
            </span>
          )}
          <button onClick={share} className={pill}><Icon name={copied ? 'check' : 'share'} size={16} />{t(copied ? 'copied' : 'share')}</button>
          <button onClick={() => toggleSaved(d.video)} aria-pressed={saved} className={pill}>
            <Icon name="bookmark" size={16} solid={saved} className={saved ? 'text-accent' : ''} />{t(saved ? 'saved' : 'save')}
          </button>
        </div>
      </div>
      <div className="rounded-3xl border border-line bg-card p-3.5">
        {meta && <p className="mb-1.5 text-[13.5px] font-semibold">{meta}</p>}
        <p className={`whitespace-pre-line break-words text-[14px] leading-relaxed ${open ? '' : 'line-clamp-3'}`}><RichText text={d.description} /></p>
        {open && d.chapters.length > 0 && <Chapters chapters={d.chapters} />}
        <button onClick={() => setOpen(!open)} className="mt-1.5 text-[13.5px] font-semibold hover:text-accent">{t(open ? 'showLess' : 'showMore')}</button>
      </div>
    </section>
  )
}

function Chapters({ chapters }: { chapters: Chapter[] }) {
  const t = useT()
  return (
    <div className="mt-4">
      <h2 className="mb-2 text-sm font-semibold">{t('chapters')}</h2>
      <ol className="flex gap-3 overflow-x-auto pb-1">
        {chapters.map((c) => (
          <li key={c.start} className="w-40 shrink-0">
            <button onClick={() => seekTo(c.start)} className="press block text-left">
              {c.thumbnail && <img src={c.thumbnail} alt="" className="aspect-video w-full rounded-xl object-cover" />}
              <span className="mt-1 line-clamp-2 block text-[13px] font-medium">{c.title}</span>
              <span className="text-[12px] text-accent">{clock(c.start)}</span>
            </button>
          </li>
        ))}
      </ol>
    </div>
  )
}

function AboutSkeleton() {
  return (
    <div className="flex flex-col gap-4" aria-busy="true">
      <div className="skeleton h-6 w-3/4 rounded-full" />
      <div className="flex items-center gap-3"><div className="skeleton size-11 rounded-full" /><div className="skeleton h-4 w-40 rounded-full" /></div>
      <div className="skeleton h-24 rounded-xl" />
    </div>
  )
}
