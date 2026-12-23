import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams, useSearch } from '@tanstack/react-router'
import { MotionConfig, motion } from 'motion/react'
import { useEffect, useRef, useState } from 'react'
import { channelPage, channelSearch, channelTab } from '@capytube/youtube'
import type { ChannelTab, FeedItem, Page } from '@capytube/core'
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
  // Which way the page slides in: from the side of the tab that was pressed.
  const [from, setFrom] = useState(0)
  if (info.isError) return <Message text={t('loadError')} onRetry={() => void info.refetch()} />
  const d = info.data
  const tab = asked && d?.tabs.includes(asked) ? asked : d?.tabs[0]
  const show = (search: { tab?: ChannelTab; q?: string }) => void navigate({ to: '/channel/$id', params: { id }, search, replace: true, resetScroll: false })
  const open = (next: ChannelTab) => {
    setFrom(q || !tab ? 0 : Math.sign(d!.tabs.indexOf(next) - d!.tabs.indexOf(tab)))
    show({ tab: next })
  }

  return (
    <MotionConfig reducedMotion="user">
    <section className="mx-auto flex max-w-[1500px] flex-col gap-6">
      <ChannelHeader id={id} details={d} />
      {d && (
        <div className="flex items-end justify-between gap-6 border-b border-line">
          <Tabs label={d.channel.name} tabs={d.tabs} value={q ? undefined : tab} onChange={open} />
          {d.canSearch && <SearchBox key={id} q={q} onSearch={(q) => { setFrom(0); show({ tab: asked, q }) }} />}
        </div>
      )}
      {!d ? <VideoGridSkeleton /> : (
        <motion.div key={`${id} ${q ? `q:${q}` : tab}`} initial={{ opacity: 0, x: from * 28, y: from ? 0 : 8 }} animate={{ opacity: 1, x: 0, y: 0 }} transition={{ type: 'spring', visualDuration: 0.34, bounce: 0 }}>
          {q ? <ChannelFeed name={q} load={() => channelSearch(yt, id, q)} id={id} empty={t('noResults', q)} />
            : tab === 'home' ? <ChannelHome details={d} onTab={open} />
            : tab === 'posts' ? <Posts id={id} />
            : tab ? <ChannelFeed name={`tab:${tab}`} load={() => channelTab(yt, id, tab)} id={id} empty={t('nothingHere')} />
            : <Message text={t('nothingHere')} />}
        </motion.div>
      )}
    </section>
    </MotionConfig>
  )
}

/** The tabs as plain words on a hairline; a short line glides to the one that is open. */
function Tabs({ label, tabs, value, onChange }: { label: string; tabs: ChannelTab[]; value?: ChannelTab; onChange(tab: ChannelTab): void }) {
  const t = useT()
  return (
    <nav aria-label={label} className="-mb-px flex min-w-0 gap-6 overflow-x-auto [scrollbar-width:none]">
      {tabs.map((tab) => (
        <button key={tab} aria-current={tab === value ? 'page' : undefined} onClick={() => onChange(tab)}
          className={`relative h-11 shrink-0 text-[14.5px] font-semibold transition-colors duration-200 focus-visible:outline-offset-[-2px] ${tab === value ? 'text-fg' : 'text-muted hover:text-fg'}`}>
          {t(LABELS[tab])}
          {tab === value && <motion.span layoutId="channel-tab" className="absolute inset-x-0 bottom-0 h-[2.5px] bg-accent" style={{ borderRadius: 2 }} transition={{ type: 'spring', visualDuration: 0.32, bounce: 0.18 }} />}
        </button>
      ))}
    </nav>
  )
}

/** A magnifier that opens into a field when pressed, and closes again when left empty. */
function SearchBox({ q = '', onSearch }: { q?: string; onSearch(q?: string): void }) {
  const t = useT()
  const input = useRef<HTMLInputElement>(null)
  // Choosing a tab ends the search: the field empties and folds up.
  useEffect(() => { input.current!.value = q }, [q])
  return (
    <form role="search" className="flex h-11 shrink-0 items-center gap-1" onSubmit={(e) => { e.preventDefault(); onSearch(input.current!.value.trim() || undefined) }}>
      <label title={t('searchChannel')} className="flex cursor-pointer items-center text-muted transition-colors duration-200 focus-within:text-fg hover:text-fg">
        <span className="grid size-8 place-items-center"><Icon name="search" size={18} /></span>
        <input ref={input} name="q" defaultValue={q} aria-label={t('searchChannel')} placeholder={t('searchChannel')} autoComplete="off"
          className="w-0 bg-transparent text-[14px] text-fg outline-none transition-[width] duration-300 ease-[cubic-bezier(.2,.9,.25,1)] placeholder:text-muted not-placeholder-shown:w-44 focus:w-44" />
      </label>
      {q && <button type="button" aria-label={t('clear')} onClick={() => onSearch(undefined)} className="press grid size-7 place-items-center text-muted hover:text-fg"><Icon name="close" size={15} /></button>}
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
    <div className="animate-[ambient_260ms_ease-out]">
      <FeedGrid items={feed.items} browsing />
      <FeedEnd feed={feed} skeleton={<VideoGridSkeleton count={4} />} />
    </div>
  )
}
