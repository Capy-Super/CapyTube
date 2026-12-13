import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { latestFrom, nextPage, subscriptionsFeed } from '@capytube/youtube'
import type { FeedItem, Page, Video } from '@capytube/core'
import { useLoadMore } from '../../shared/useLoadMore'
import { useAccount, useYouTube } from '../../shared/youtube'
import { readSubscriptions, useLibrary } from '../../library/store'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { Icon } from '../../ui/Icon'
import { Message } from '../../ui/Message'
import { VideoGridSkeleton } from '../../ui/Skeleton'
import { links } from '../../ui/links'

/**
 * New videos from the channels subscribed to on this computer, newest first, read from the
 * channels' public feeds as Piped does. Subscriptions can be brought over from another app.
 */
export function SubscriptionsPage() {
  const { profile } = useAccount()
  return profile ? <AccountSubscriptions /> : <LocalSubscriptions />
}

/** Signed in: YouTube's own Subscriptions feed for the account. */
function AccountSubscriptions() {
  const t = useT()
  const yt = useYouTube()
  const feed = useInfiniteQuery({
    queryKey: ['account-subscriptions'],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<Page<FeedItem>> => (pageParam ? nextPage(pageParam) : subscriptionsFeed(yt)),
    getNextPageParam: (last) => last.next,
  })
  const sentinel = useLoadMore(() => void feed.fetchNextPage(), feed.hasNextPage && !feed.isFetchingNextPage)
  return (
    <section className="flex flex-col gap-6">
      <h1 className="font-display text-[22px] font-bold tracking-tight">{t('subscriptions')}</h1>
      {feed.isPending ? <VideoGridSkeleton /> : feed.isError ? <Message text={t('loadError')} onRetry={() => void feed.refetch()} /> : (() => {
        // As on YouTube: the Shorts on a shelf of their own, the videos in the grid below.
        const items = feed.data.pages.flatMap((p) => p.items)
        const shorts = items.filter((item): item is Video => item.kind === 'video' && Boolean(item.isShort))
        return (
          <>
            {shorts.length > 0 && <ShortsShelf shorts={shorts} />}
            <FeedGrid items={items.filter((item) => !(item.kind === 'video' && item.isShort))} />
          </>
        )
      })()}
      <div ref={sentinel} />
      {feed.isFetchingNextPage && <VideoGridSkeleton count={4} />}
    </section>
  )
}

/** Tall Shorts side by side, scrolled sideways. */
function ShortsShelf({ shorts }: { shorts: Video[] }) {
  const t = useT()
  return (
    <div className="flex flex-col gap-3">
      <h2 className="flex items-center gap-2 text-[17px] font-semibold"><Icon name="shorts" size={20} className="text-accent" />{t('shorts')}</h2>
      <ul className="-mx-1 flex gap-3 overflow-x-auto px-1 pb-2">
        {shorts.slice(0, 16).map((short) => (
          <li key={short.id} className="w-[180px] shrink-0">
            <a href={links.short(short.id)} className="card block">
              <span className="thumb block aspect-[9/16] overflow-hidden rounded-xl bg-fill"><img src={short.thumbnail} alt="" loading="lazy" className="size-full object-cover" /></span>
              <h3 className="mt-2 line-clamp-2 text-[14px] font-semibold leading-snug">{short.title}</h3>
              {short.views && <p className="text-[12.5px] text-muted">{short.views}</p>}
            </a>
          </li>
        ))}
      </ul>
    </div>
  )
}

/** Not signed in: the channels subscribed to on this computer. */
function LocalSubscriptions() {
  const t = useT()
  const yt = useYouTube()
  const subscriptions = useLibrary((s) => s.subscriptions)
  const ids = subscriptions.map((c) => c.id)
  const feed = useQuery({ queryKey: ['subscriptions', ids], queryFn: () => latestFrom(yt, ids), enabled: ids.length > 0, staleTime: 10 * 60_000 })

  return (
    <section className="flex flex-col gap-6">
      <header className="flex items-center gap-4">
        <h1 className="font-display text-[22px] font-bold tracking-tight">{t('subscriptions')}</h1>
        <div className="ml-auto"><ImportButton /></div>
      </header>
      {subscriptions.length > 0 && (
        <ul className="-mx-1 flex gap-4 overflow-x-auto px-1 pb-1">
          {subscriptions.map((c) => (
            <li key={c.id}>
              <a href={links.channel(c.id)} className="press flex w-[76px] flex-col items-center gap-1.5 text-center">
                {c.avatar ? <img src={c.avatar} alt="" className="size-14 rounded-full bg-fill" /> : <span className="grid size-14 place-items-center rounded-full bg-accent-soft text-lg font-bold text-on-accent-soft">{c.name[0]}</span>}
                <span className="line-clamp-1 w-full text-[12px] text-muted">{c.name}</span>
              </a>
            </li>
          ))}
        </ul>
      )}
      {ids.length === 0 ? <Message text={t('noSubscriptions')} />
        : feed.isPending ? <VideoGridSkeleton />
        : feed.isError ? <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
        : <FeedGrid items={feed.data} />}
    </section>
  )
}

/** Brings subscriptions over from YouTube Takeout, NewPipe, LibreTube or Piped. */
function ImportButton() {
  const t = useT()
  const add = useLibrary((s) => s.addSubscriptions)
  const input = useRef<HTMLInputElement>(null)
  const [note, setNote] = useState('')
  async function read(file: File) {
    try {
      setNote(t('imported', String(add(readSubscriptions(await file.text())))))
    } catch {
      setNote(t('importFailed'))
    }
  }
  return (
    <div className="flex items-center gap-3">
      {note && <span role="status" className="text-[13px] text-muted">{note}</span>}
      <input ref={input} type="file" accept=".csv,.json,text/csv,application/json" hidden
        onChange={(e) => { const file = e.target.files?.[0]; if (file) void read(file); e.target.value = '' }} />
      <button onClick={() => input.current?.click()} title={t('importHint')}
        className="press flex h-9 items-center gap-2 rounded-full bg-fill px-4 text-[13.5px] font-semibold hover:bg-[var(--line)]">
        <Icon name="upload" size={17} />{t('importSubscriptions')}
      </button>
    </div>
  )
}
