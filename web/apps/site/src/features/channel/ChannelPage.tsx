import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams, useSearch } from '@tanstack/react-router'
import { channelPage, channelSearch, channelTab } from '@capytube/youtube'
import type { ChannelTab, FeedItem, Page } from '@capytube/core'
import { Segmented } from '../../ui/Segmented'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useT, type Key } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Icon } from '../../ui/Icon'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'
import { ChannelHeader } from './ChannelHeader'
import { ChannelHome } from './ChannelHome'
import { Posts } from './Posts'

const LABELS: Record<ChannelTab, Key> = {
  home: 'home', videos: 'videos', shorts: 'shorts', streams: 'live', releases: 'releases', podcasts: 'podcasts', playlists: 'playlists', posts: 'posts',
}

/** A channel, laid out as on YouTube: who they are, then the tabs they have, Home first. */
export function ChannelPage() {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const { id } = useParams({ from: '/channel/$id' })
  // In the address, so Back from a video finds the same tab.
  const { tab: asked, q } = useSearch({ from: '/channel/$id' })
  const info = useQuery({ queryKey: ['channel', id], queryFn: () => channelPage(yt, id), staleTime: Infinity })
  if (info.isError) return <Message text={t('loadError')} onRetry={() => void info.refetch()} />
  const d = info.data
  const tab = asked && d?.tabs.includes(asked) ? asked : d?.tabs[0]
  const show = (search: { tab?: ChannelTab; q?: string }) => void navigate({ to: '/channel/$id', params: { id }, search, replace: true, resetScroll: false })

  return (
    <section className="mx-auto flex max-w-[1500px] flex-col gap-6">
      <ChannelHeader id={id} details={d} />
      {d && (
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Segmented<ChannelTab> label={d.channel.name} value={q ? undefined : tab} onChange={(tab) => show({ tab })} options={d.tabs.map((value) => ({ value, label: t(LABELS[value]) }))} />
          {d.canSearch && <SearchBox key={`${id} ${q ?? ''}`} q={q} onSearch={(q) => show({ tab: asked, q })} />}
        </div>
      )}
      {!d ? <VideoGridSkeleton />
        : q ? <ChannelFeed key={q} name={q} load={() => channelSearch(yt, id, q)} id={id} empty={t('noResults', q)} />
        : tab === 'home' ? <ChannelHome details={d} onTab={(tab) => show({ tab })} />
        : tab === 'posts' ? <Posts id={id} />
        : tab ? <ChannelFeed key={tab} name={`tab:${tab}`} load={() => channelTab(yt, id, tab)} id={id} empty={t('nothingHere')} />
        : <Message text={t('nothingHere')} />}
    </section>
  )
}

function SearchBox({ q, onSearch }: { q?: string; onSearch(q?: string): void }) {
  const t = useT()
  return (
    <form role="search" className="flex h-8 w-60 items-center gap-2 rounded-lg bg-fill px-2.5 focus-within:shadow-[0_0_0_1px_var(--accent)]"
      onSubmit={(e) => { e.preventDefault(); onSearch(String(new FormData(e.currentTarget).get('q')).trim() || undefined) }}>
      <Icon name="search" size={15} className="shrink-0 text-muted" />
      <input name="q" defaultValue={q} aria-label={t('searchChannel')} placeholder={t('searchChannel')} autoComplete="off" className="min-w-0 flex-1 bg-transparent text-[13px] outline-none placeholder:text-muted" />
      {q && <button type="button" aria-label={t('clear')} onClick={() => onSearch(undefined)} className="press text-muted hover:text-fg"><Icon name="close" size={14} /></button>}
    </form>
  )
}

/** A tab's videos or playlists, or what a search found; more as the page scrolls. */
function ChannelFeed({ id, name, load, empty }: { id: string; name: string; load(): Promise<Page<FeedItem>>; empty: string }) {
  const t = useT()
  const feed = useFeed({ queryKey: ['channel-feed', id, name], first: load, staleTime: Infinity, gcTime: 60 * 60_000 })
  if (feed.failed) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  if (feed.isPending) return <VideoGridSkeleton />
  if (feed.items.length === 0) return <Message text={empty} />
  return (
    <div>
      <FeedGrid items={feed.items} browsing />
      <FeedEnd feed={feed} skeleton={<VideoGridSkeleton count={4} />} />
    </div>
  )
}
