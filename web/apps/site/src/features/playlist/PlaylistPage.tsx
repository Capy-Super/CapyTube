import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useNavigate, useSearch } from '@tanstack/react-router'
import type { FeedItem, Page } from '@capytube/core'
import { nextPage, playlistPage } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useLoadMore } from '../../shared/useLoadMore'
import { useT } from '../../i18n'
import { FeedList } from '../../ui/Cards'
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
  const info = useQuery({ queryKey: ['playlist', list], queryFn: () => playlistPage(yt, list), enabled: list.length > 0 })
  const videos = useInfiniteQuery({
    queryKey: ['playlist-videos', list],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<Page<FeedItem>> => (pageParam ? nextPage(pageParam) : Promise.resolve(info.data!.videos)),
    getNextPageParam: (last) => last.next,
    enabled: info.isSuccess,
  })
  const sentinel = useLoadMore(() => void videos.fetchNextPage(), videos.hasNextPage && !videos.isFetchingNextPage)

  if (info.isError) return <Message text={t('loadError')} onRetry={() => void info.refetch()} />
  const d = info.data
  const items = videos.data?.pages.flatMap((p) => p.items) ?? []
  const first = items.find((item) => item.kind === 'video')
  const play = (shuffle: boolean) => {
    const pool = items.filter((item) => item.kind === 'video')
    const pick = shuffle ? pool[Math.floor(Math.random() * pool.length)] : first
    if (pick) void navigate({ to: '/watch', search: { v: pick.id, list } })
  }
  return (
    <section className="mx-auto grid max-w-[1400px] grid-cols-[360px_minmax(0,1fr)] items-start gap-8">
      <aside className="sticky top-[88px] overflow-hidden rounded-3xl border border-line">
        {/* The picture, blurred, lights the card from behind. */}
        {d?.playlist.thumbnail && <img src={d.playlist.thumbnail} alt="" className="absolute inset-0 size-full scale-125 object-cover opacity-40 blur-3xl" />}
        <div className="relative flex flex-col gap-4 bg-[var(--glass)] p-5 backdrop-blur-xl">
          {d ? <img src={d.playlist.thumbnail} alt="" className="aspect-video w-full rounded-2xl bg-fill object-cover shadow-soft" /> : <div className="skeleton aspect-video rounded-2xl" />}
          {d ? <h1 className="font-display text-[24px] font-bold leading-tight tracking-tight">{d.playlist.title}</h1> : <div className="skeleton h-7 w-3/4 rounded-full" />}
          {d?.playlist.channel?.name && (
            <a href={d.playlist.channel.id ? links.channel(d.playlist.channel.id) : undefined} className="text-[14px] font-semibold hover:text-accent">{d.playlist.channel.name}</a>
          )}
          {d && <p className="text-[13px] text-muted">{[d.playlist.count, d.views, d.updated].filter(Boolean).join(' · ')}</p>}
          <div className="flex gap-2">
            <button onClick={() => play(false)} disabled={!first} className="press flex h-10 flex-1 items-center justify-center gap-2 rounded-full bg-fg text-[14px] font-semibold text-[var(--bg)] disabled:opacity-40">
              <Icon name="play" solid size={18} />{t('playAll')}
            </button>
            <button onClick={() => play(true)} disabled={!first} className="press flex h-10 flex-1 items-center justify-center gap-2 rounded-full bg-fill text-[14px] font-semibold hover:bg-[var(--line)] disabled:opacity-40">
              <Icon name="shuffle" size={18} />{t('shuffle')}
            </button>
          </div>
          {d?.description && <p className="line-clamp-4 whitespace-pre-line text-[13px] text-muted">{d.description}</p>}
        </div>
      </aside>
      <div className="flex flex-col gap-3">
        {!videos.data ? <VideoListSkeleton /> : items.length === 0 ? <Message text={t('nothingHere')} /> : <FeedList items={items} layout="rows" browsing list={list} />}
        <div ref={sentinel} />
        {videos.isFetchingNextPage && <VideoListSkeleton count={3} />}
      </div>
    </section>
  )
}
