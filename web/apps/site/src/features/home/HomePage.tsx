import { useEffect } from 'react'
import { home, search } from '@capytube/youtube'
import type { FeedItem, Page } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useLanguage, useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'

type HomePage = Page<FeedItem> & { discover?: boolean }

/**
 * Home, fresh when the app opens and whenever the logo or Home is pressed (Shell.tsx resets it);
 * going Back finds the same list where it was left. Without an account YouTube's Home is empty, so
 * popular videos stand in.
 */
export function HomePage() {
  const t = useT()
  const yt = useYouTube()
  const language = useLanguage()
  const feed = useFeed<FeedItem, HomePage>({
    queryKey: ['home', language],
    first: async () => {
      const own = await home(yt)
      if (own.items.length > 0) return own
      return { ...(await search(yt, language === 'vi' ? 'thịnh hành' : 'trending', 'video')), discover: true }
    },
    staleTime: Infinity,
    gcTime: 30 * 60_000,
  })
  // Home is up and the line is free: get ready for the first video.
  const ready = Boolean(feed.first)
  useEffect(() => {
    if (ready) void import('@capytube/youtube/playback').then(({ prepare }) => prepare(yt), () => undefined)
  }, [ready, yt])

  if (feed.failed) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  if (!feed.first) return <VideoGridSkeleton />
  if (feed.items.length === 0) return <Message text={t('nothingHere')} />
  return (
    <section>
      {feed.first.discover && (
        <header className="mb-6 flex items-baseline gap-3">
          <h1 className="font-display text-[22px] font-bold tracking-tight">{t('homeDiscover')}</h1>
          <p className="text-[13px] text-muted">{t('homeSignedOutHint')}</p>
        </header>
      )}
      <FeedGrid items={feed.items} />
      <FeedEnd feed={feed} skeleton={<VideoGridSkeleton count={4} />} />
    </section>
  )
}
