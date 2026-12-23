import { useNavigate, useSearch } from '@tanstack/react-router'
import { search, type SearchKind } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useT } from '../../i18n'
import { FeedList } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Message } from '../../ui/Message'
import { Segmented } from '../../ui/Segmented'
import { VideoListSkeleton } from '../../ui/Skeleton'

export function SearchPage() {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const { q, kind = 'all' } = useSearch({ from: '/search' })
  const results = useFeed({ queryKey: ['search', q, kind], first: () => search(yt, q, kind), enabled: q.length > 0 })
  const kinds: { value: SearchKind; label: string }[] = [
    { value: 'all', label: t('kindAll') }, { value: 'video', label: t('kindVideos') },
    { value: 'channel', label: t('kindChannels') }, { value: 'playlist', label: t('kindPlaylists') },
  ]

  return (
    <section className="mx-auto flex max-w-[1120px] flex-col gap-6">
      <div>
        <Segmented label={t('search')} options={kinds} value={kind} onChange={(next) => void navigate({ to: '/search', search: { q, kind: next === 'all' ? undefined : next } })} />
      </div>
      {results.failed ? <Message text={t('loadError')} onRetry={() => void results.refetch()} />
        : results.isPending ? <VideoListSkeleton />
        : results.items.length === 0 ? <Message text={t('noResults', q)} /> : (
          <div>
            <FeedList items={results.items} layout="rows" />
            <FeedEnd feed={results} skeleton={<VideoListSkeleton count={3} />} />
          </div>
        )}
    </section>
  )
}
