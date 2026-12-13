import { useQuery } from '@tanstack/react-query'
import { useParams } from '@tanstack/react-router'
import { exploreTopic } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useT, type Key } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { Icon, type IconName } from '../../ui/Icon'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'

export type Topic = 'music' | 'gaming' | 'news' | 'sports' | 'live'

/** YouTube's own topic channels behind each Explore entry. */
export const TOPICS: Record<Topic, { id: string; icon: IconName; label: Key }> = {
  music: { id: 'UC-9-kyTW8ZkZNDHQJ6FgpwQ', icon: 'music', label: 'music' },
  gaming: { id: 'UCOpNcN46UbXVtpKMrmU4Abg', icon: 'game', label: 'gaming' },
  news: { id: 'UCYfdidRxbB8Qhf0Nx7ioOYw', icon: 'news', label: 'news' },
  sports: { id: 'UCEgdi0XIXXZ-qJOFPf4JSKw', icon: 'trophy', label: 'sports' },
  live: { id: 'UC4R8DWoMoI7CAwX8_LjQHig', icon: 'live', label: 'live' },
}

/** One Explore topic: every video on its YouTube shelves. */
export function ExplorePage() {
  const t = useT()
  const yt = useYouTube()
  const { topic } = useParams({ from: '/explore/$topic' })
  const entry = TOPICS[topic as Topic] ?? TOPICS.music
  const feed = useQuery({ queryKey: ['explore', entry.id], queryFn: () => exploreTopic(yt, entry.id, t(entry.label)), staleTime: 10 * 60_000 })
  return (
    <section className="flex flex-col gap-6">
      <h1 className="flex items-center gap-3 font-display text-[24px] font-bold tracking-tight">
        <span className="grid size-11 place-items-center rounded-2xl bg-accent-soft text-on-accent-soft"><Icon name={entry.icon} size={24} /></span>{t(entry.label)}
      </h1>
      {feed.isPending ? <VideoGridSkeleton /> : feed.isError ? <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
        : feed.data.length === 0 ? <Message text={t('nothingHere')} /> : <FeedGrid items={feed.data} />}
    </section>
  )
}
