import { useInfiniteQuery } from '@tanstack/react-query'
import { home, nextPage, search } from '@capytube/youtube'
import type { FeedItem, Page } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useLoadMore } from '../../shared/useLoadMore'
import { useLanguage, useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'

type HomePage = Page<FeedItem> & { discover?: boolean }

/**
 * Home, fresh every time it is opened, as on YouTube: the skeleton shows until new videos are in.
 * Without an account YouTube's Home is empty, so popular videos stand in.
 */
export function HomePage() {
  const t = useT()
  const yt = useYouTube()
  const language = useLanguage()
  const feed = useInfiniteQuery({
    queryKey: ['home', language],
    initialPageParam: undefined as string | undefined,
    queryFn: async ({ pageParam }): Promise<HomePage> => {
      if (pageParam) return nextPage(pageParam)
      const own = await home(yt)
      if (own.items.length > 0) return own
      return { ...(await search(yt, language === 'vi' ? 'thịnh hành' : 'trending', 'video')), discover: true }
    },
    getNextPageParam: (last) => last.next,
    staleTime: 0,
    refetchOnMount: 'always',
    gcTime: 0,
  })
  const sentinel = useLoadMore(() => void feed.fetchNextPage(), feed.hasNextPage && !feed.isFetchingNextPage)

  if (feed.isPending) return <VideoGridSkeleton />
  if (feed.isError) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  const items = feed.data.pages.flatMap((p) => p.items)
  if (items.length === 0) return <Message text={t('nothingHere')} />
  return (
    <section>
      {feed.data.pages[0]?.discover && (
        <header className="mb-6 flex items-baseline gap-3">
          <h1 className="font-display text-[22px] font-bold tracking-tight">{t('homeDiscover')}</h1>
          <p className="text-[13px] text-muted">{t('homeSignedOutHint')}</p>
        </header>
      )}
      <FeedGrid items={items} />
      <div ref={sentinel} />
      {feed.isFetchingNextPage && <div className="mt-8"><VideoGridSkeleton count={4} /></div>}
    </section>
  )
}
