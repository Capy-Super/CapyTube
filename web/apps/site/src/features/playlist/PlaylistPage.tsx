import { useQuery } from '@tanstack/react-query'
import { useNavigate, useSearch } from '@tanstack/react-router'
import { playlistPage } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useT } from '../../i18n'
import { FeedList } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Icon } from '../../ui/Icon'
import { links } from '../../ui/links'
import { Message } from '../../ui/Message'
import { VideoListSkeleton } from '../../ui/Skeleton'

/** A playlist: a glass card with its picture, name and owner beside its videos in order. */
export function PlaylistPage() {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const { list } = useSearch({ from: '/playlist' })
  const info = useQuery({ queryKey: ['playlist', list], queryFn: () => playlistPage(yt, list), enabled: list.length > 0, staleTime: Infinity })
  // Kept as long as the page above, whose first videos and way to the next ones it uses.
  const videos = useFeed({
    queryKey: ['playlist-videos', list, info.dataUpdatedAt],
    first: () => Promise.resolve(info.data!.videos),
    enabled: info.isSuccess,
    staleTime: Infinity,
    gcTime: 60 * 60_000,
  })

  if (info.isError) return <Message text={t('loadError')} onRetry={() => void info.refetch()} />
  const d = info.data
  const { items } = videos
  const first = items.find((item) => item.kind === 'video')
  const play = (shuffle: boolean) => {
    const pool = items.filter((item) => item.kind === 'video')
    const pick = shuffle ? pool[Math.floor(Math.random() * pool.length)] : first
    if (pick) void navigate({ to: '/watch', search: { v: pick.id, list } })
  }
  return (
    <section className="mx-auto grid max-w-[1400px] items-start desk:grid-cols-[360px_minmax(0,1fr)] gap-8">
      <aside className="relative overflow-hidden desk:sticky desk:top-[76px] rounded-3xl border border-line">
        {/* The picture, blurred, lights the card from behind. */}
        {d?.playlist.thumbnail && <img src={d.playlist.thumbnail} alt="" className="absolute inset-0 size-full scale-125 object-cover opacity-40 blur-3xl" />}
        <div className="relative flex flex-col gap-4 bg-card p-4 max-desk:grid max-desk:grid-cols-[260px_minmax(0,1fr)] max-desk:gap-x-5 max-desk:gap-y-2">
          {d ? <img src={d.playlist.thumbnail} alt="" className="aspect-video w-full rounded-2xl bg-fill object-cover shadow-soft max-desk:row-span-6" /> : <div className="skeleton aspect-video rounded-2xl max-desk:row-span-6" />}
          {d ? <h1 className="font-display text-[20px] font-bold leading-tight tracking-tight">{d.playlist.title}</h1> : <div className="skeleton h-7 w-3/4 rounded-full" />}
          {d?.playlist.channel?.name && (
            <a href={d.playlist.channel.id ? links.channel(d.playlist.channel.id) : undefined} className="text-[14px] font-semibold hover:text-accent">{d.playlist.channel.name}</a>
          )}
          {d && <p className="text-[13px] text-muted">{[d.playlist.count, d.views, d.updated].filter(Boolean).join(' · ')}</p>}
          <div className="flex gap-2">
            <button onClick={() => play(false)} disabled={!first} className="btn btn-main flex-1">
              <Icon name="play" solid size={16} />{t('playAll')}
            </button>
            <button onClick={() => play(true)} disabled={!first} className="btn flex-1">
              <Icon name="shuffle" size={16} />{t('shuffle')}
            </button>
          </div>
          {d?.description && <p className="line-clamp-4 whitespace-pre-line text-[13px] text-muted">{d.description}</p>}
        </div>
      </aside>
      <div>
        {videos.isPending ? <VideoListSkeleton /> : items.length === 0 ? <Message text={t('nothingHere')} /> : <FeedList items={items} layout="rows" browsing list={list} />}
        <FeedEnd feed={videos} skeleton={<VideoListSkeleton count={3} />} />
      </div>
    </section>
  )
}
