import { useQuery } from '@tanstack/react-query'
import { accountPlaylists, watchHistory } from '@capytube/youtube'
import { useAccount, useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useLibrary } from '../../library/store'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { ClearHistory } from '../../ui/ClearHistory'
import { FeedEnd } from '../../ui/FeedEnd'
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
  if (profile) return <AccountHistory />
  return (
    <section className="flex flex-col gap-6">
      <Title action={local.length > 0 && <ClearHistory />}>{t('history')}</Title>
      {local.length === 0 ? <Message text={t('noHistory')} /> : <FeedGrid items={local} browsing />}
    </section>
  )
}

function AccountHistory() {
  const t = useT()
  const yt = useYouTube()
  const feed = useFeed({ queryKey: ['account-history'], first: () => watchHistory(yt) })
  return (
    <section className="flex flex-col gap-6">
      <Title>{t('history')}</Title>
      {feed.failed ? <Message text={t('loadError')} onRetry={() => void feed.refetch()} /> : feed.isPending ? <VideoGridSkeleton /> : feed.items.length === 0 ? <Message text={t('noHistory')} /> : (
        <div>
          <FeedGrid items={feed.items} browsing />
          <FeedEnd feed={feed} skeleton={<VideoGridSkeleton count={4} />} />
        </div>
      )}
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
