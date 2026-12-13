import { useInfiniteQuery } from '@tanstack/react-query'
import { useNavigate, useSearch } from '@tanstack/react-router'
import { nextPage, search, type SearchKind } from '@capytube/youtube'
import type { FeedItem, Page } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useLoadMore } from '../../shared/useLoadMore'
import { useT } from '../../i18n'
import { FeedList } from '../../ui/Cards'
import { Message } from '../../ui/Message'
import { Segmented } from '../../ui/Segmented'
import { VideoListSkeleton } from '../../ui/Skeleton'

export function SearchPage() {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const { q, kind = 'all' } = useSearch({ from: '/search' })
  const results = useInfiniteQuery({
    queryKey: ['search', q, kind],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<Page<FeedItem>> => (pageParam ? nextPage(pageParam) : search(yt, q, kind)),
    getNextPageParam: (last) => last.next,
    enabled: q.length > 0,
  })
  const sentinel = useLoadMore(() => void results.fetchNextPage(), results.hasNextPage && !results.isFetchingNextPage)
  const kinds: { value: SearchKind; label: string }[] = [
    { value: 'all', label: t('kindAll') }, { value: 'video', label: t('kindVideos') },
    { value: 'channel', label: t('kindChannels') }, { value: 'playlist', label: t('kindPlaylists') },
  ]

  return (
    <section className="mx-auto flex max-w-[1120px] flex-col gap-6">
      <div>
        <Segmented label={t('search')} options={kinds} value={kind} onChange={(next) => void navigate({ to: '/search', search: { q, kind: next === 'all' ? undefined : next } })} />
      </div>
      {results.isPending ? <VideoListSkeleton /> : results.isError ? <Message text={t('loadError')} onRetry={() => void results.refetch()} /> : (() => {
        const items = results.data.pages.flatMap((p) => p.items)
        if (items.length === 0) return <Message text={t('noResults', q)} />
        return (
          <>
            <FeedList items={items} layout="rows" />
            <div ref={sentinel} />
            {results.isFetchingNextPage && <VideoListSkeleton count={3} />}
          </>
        )
      })()}
    </section>
  )
}
