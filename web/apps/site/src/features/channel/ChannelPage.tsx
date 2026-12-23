import { useQuery } from '@tanstack/react-query'
import { useParams } from '@tanstack/react-router'
import { channelPage, channelTab, type ChannelTab } from '@capytube/youtube'
import { useState } from 'react'
import { Segmented } from '../../ui/Segmented'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'
import { SubscribeButton } from '../../ui/SubscribeButton'

/** A channel: banner, who they are, subscribe, and their videos newest first. */
export function ChannelPage() {
  const t = useT()
  const yt = useYouTube()
  const { id } = useParams({ from: '/channel/$id' })
  const info = useQuery({ queryKey: ['channel', id], queryFn: () => channelPage(yt, id), staleTime: Infinity })
  const [tab, setTab] = useState<ChannelTab>('videos')
  // Kept as long as the page above, whose first videos and way to the next ones it uses.
  const videos = useFeed({
    queryKey: ['channel-videos', id, tab, info.dataUpdatedAt],
    first: () => (tab === 'videos' ? Promise.resolve(info.data!.videos) : channelTab(yt, id, tab)),
    enabled: info.isSuccess,
    staleTime: Infinity,
    gcTime: 60 * 60_000,
  })

  if (info.isError) return <Message text={t('loadError')} onRetry={() => void info.refetch()} />
  const d = info.data
  return (
    <section className="mx-auto flex max-w-[1500px] flex-col gap-6">
      {d?.banner ? <img src={d.banner} alt="" className="aspect-[6/1] w-full rounded-2xl bg-fill object-cover" /> : !d && <div className="skeleton aspect-[6/1] rounded-2xl" />}
      <header className="flex items-center gap-6">
        {d ? <img src={d.channel.avatar} alt="" className="size-32 rounded-full bg-fill" /> : <div className="skeleton size-32 rounded-full" />}
        <div className="flex min-w-0 flex-col gap-2">
          {d ? <h1 className="font-display text-[28px] font-bold leading-tight tracking-tight">{d.channel.name}</h1> : <div className="skeleton h-9 w-72 rounded-full" />}
          {d && <p className="text-[14px] text-muted">{[d.handle, d.channel.subscribers, d.videoCount].filter(Boolean).join(' · ')}</p>}
          {d?.description && <p className="line-clamp-2 max-w-3xl text-[14px] text-muted">{d.description}</p>}
          {d && <div className="mt-1"><SubscribeButton channel={{ id, name: d.channel.name, avatar: d.channel.avatar }} /></div>}
        </div>
      </header>
      <div>
        <Segmented<ChannelTab> label={t('videos')} value={tab} onChange={setTab}
          options={[{ value: 'videos', label: t('videos') }, { value: 'shorts', label: t('shorts') }, { value: 'streams', label: t('live') }, { value: 'playlists', label: t('kindPlaylists') }]} />
      </div>
      {videos.failed ? <Message text={t('loadError')} onRetry={() => void videos.refetch()} /> : videos.isPending ? <VideoGridSkeleton /> : videos.items.length === 0 ? <Message text={t('nothingHere')} /> : (
        <div>
          <FeedGrid items={videos.items} browsing />
          <FeedEnd feed={videos} skeleton={<VideoGridSkeleton count={4} />} />
        </div>
      )}
    </section>
  )
}
