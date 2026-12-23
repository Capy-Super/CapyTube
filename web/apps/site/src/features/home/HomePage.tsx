import { useNavigate, useSearch } from '@tanstack/react-router'
import { useEffect } from 'react'
import { home, search } from '@capytube/youtube'
import type { FeedItem, HomePage as Home, Page } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useLanguage, useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'
import { Tabs } from '../../ui/Tabs'

type HomePage = Home & { discover?: boolean }

/** Where each row goes in the whole list: a page counts from its own start, and two rows never touch. (The popular videos of a visitor have none.) */
function placed(pages: (Page<FeedItem> & Partial<Home>)[]) {
  const rows: Home['shelves'] = []
  let before = 0
  for (const page of pages) {
    for (const shelf of page.shelves ?? []) rows.push({ ...shelf, at: Math.max(before + shelf.at, (rows.at(-1)?.at ?? -9) + 9) })
    before += page.items.length
  }
  return rows
}

/**
 * Home, fresh when the app opens and whenever the logo or Home is pressed (Shell.tsx resets it);
 * going Back finds the same list where it was left. Without an account YouTube's Home is empty, so
 * popular videos stand in. Above it the topics YouTube offers this account; the open one is in the address.
 */
export function HomePage() {
  const t = useT()
  const yt = useYouTube()
  const language = useLanguage()
  const navigate = useNavigate()
  const { topic } = useSearch({ from: '/' })
  const feed = useFeed<FeedItem, HomePage>({
    queryKey: ['home', language, topic],
    first: async () => {
      const own = await home(yt, topic)
      if (own.items.length > 0 || own.topics.length > 0) return own
      return { ...(await search(yt, language === 'vi' ? 'thịnh hành' : 'trending', 'video')), shelves: [], topics: [], discover: true }
    },
    staleTime: Infinity,
    gcTime: 30 * 60_000,
    keep: true,
  })
  // Home is up and the line is free: get ready for the first video.
  const ready = Boolean(feed.first)
  useEffect(() => {
    if (ready) void import('@capytube/youtube/playback').then(({ prepare }) => prepare(yt), () => undefined)
  }, [ready, yt])

  if (feed.failed) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  if (!feed.first) return <VideoGridSkeleton />
  const { topics } = feed.first
  const shelves = placed(feed.pages!)
  return (
    <section>
      {topics.length > 1 && (
        <div className="mb-6 flex items-end gap-3 border-b border-line">
          <Tabs label={t('explore')} tabs={topics.map((name) => ({ value: name, label: name }))} value={topic && topics.includes(topic) ? topic : topics[0]}
            onChange={(name) => void navigate({ to: '/', search: { topic: name === topics[0] ? undefined : name }, replace: true, resetScroll: false })} />
        </div>
      )}
      {feed.first.discover && (
        <header className="mb-6 flex items-baseline gap-3">
          <h1 className="font-display text-[22px] font-bold tracking-tight">{t('homeDiscover')}</h1>
          <p className="text-[13px] text-muted">{t('homeSignedOutHint')}</p>
        </header>
      )}
      {feed.changing ? <VideoGridSkeleton /> : feed.items.length === 0 ? <Message text={t('nothingHere')} /> : (
        <div key={topic} className="animate-[ambient_260ms_ease-out]">
          <FeedGrid items={feed.items} shelves={shelves} />
          <FeedEnd feed={feed} skeleton={<VideoGridSkeleton count={4} />} />
        </div>
      )}
    </section>
  )
}
