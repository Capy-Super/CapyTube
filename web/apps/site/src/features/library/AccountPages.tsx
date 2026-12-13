import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import type { FeedItem, Page } from '@capytube/core'
import { accountPlaylists, nextPage, watchHistory } from '@capytube/youtube'
import { useAccount, useYouTube } from '../../shared/youtube'
import { useLoadMore } from '../../shared/useLoadMore'
import { useLibrary } from '../../library/store'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { Icon } from '../../ui/Icon'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'

function Title({ children, action }: { children: string; action?: React.ReactNode }) {
  return <header className="flex items-center gap-4"><h1 className="font-display text-[22px] font-bold tracking-tight">{children}</h1><span className="ml-auto">{action}</span></header>
}

/** Watch history: the YouTube account's when signed in, else the one kept on this computer. */
export function HistoryPage() {
  const t = useT()
  const { profile } = useAccount()
  const local = useLibrary((s) => s.history)
  const clear = useLibrary((s) => s.clearHistory)
  if (profile) return <AccountHistory />
  return (
    <section className="flex flex-col gap-6">
      <Title action={local.length > 0 && (
        <button onClick={clear} className="press flex h-8 items-center gap-1.5 rounded-full px-3 text-[13px] font-semibold text-muted hover:bg-fill hover:text-fg"><Icon name="trash" size={16} />{t('clearHistory')}</button>
      )}>{t('history')}</Title>
      {local.length === 0 ? <Message text={t('noHistory')} /> : <FeedGrid items={local} browsing />}
    </section>
  )
}

function AccountHistory() {
  const t = useT()
  const yt = useYouTube()
  const feed = useInfiniteQuery({
    queryKey: ['account-history'],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<Page<FeedItem>> => (pageParam ? nextPage(pageParam) : watchHistory(yt)),
    getNextPageParam: (last) => last.next,
  })
  const sentinel = useLoadMore(() => void feed.fetchNextPage(), feed.hasNextPage && !feed.isFetchingNextPage)
  return (
    <section className="flex flex-col gap-6">
      <Title>{t('history')}</Title>
      {feed.isPending ? <VideoGridSkeleton /> : feed.isError ? <Message text={t('loadError')} onRetry={() => void feed.refetch()} /> : <FeedGrid items={feed.data.pages.flatMap((p) => p.items)} browsing />}
      <div ref={sentinel} />
      {feed.isFetchingNextPage && <VideoGridSkeleton count={4} />}
    </section>
  )
}

/** The account's playlists. */
export function PlaylistsPage() {
  const t = useT()
  const yt = useYouTube()
  const { profile } = useAccount()
  const list = useQuery({ queryKey: ['account-playlists'], queryFn: () => accountPlaylists(yt), enabled: Boolean(profile) })
  return (
    <section className="flex flex-col gap-6">
      <Title>{t('playlists')}</Title>
      {!profile ? <Message text={t('signInForThis')} />
        : list.isPending ? <VideoGridSkeleton /> : list.isError ? <Message text={t('loadError')} onRetry={() => void list.refetch()} />
        : list.data.length === 0 ? <Message text={t('nothingHere')} /> : <FeedGrid items={list.data} browsing />}
    </section>
  )
}
