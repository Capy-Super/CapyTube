import { useCallback, useRef, useState } from 'react'
import type { ChannelDetails, ChannelTab, Shelf } from '@capytube/core'
import { useT } from '../../i18n'
import { allShorts, FeedCard, keyOf, ShortCard, useFiltered, VideoCard } from '../../ui/Cards'
import { Icon } from '../../ui/Icon'
import { links } from '../../ui/links'

/** A channel's Home: the video it opens with, then its rows. */
export function ChannelHome({ details: d, onTab }: { details: ChannelDetails; onTab(tab: ChannelTab): void }) {
  return (
    <div className="flex flex-col gap-9">
      {d.featured && <VideoCard video={{ ...d.featured, channel: d.channel }} layout="rows" />}
      {d.shelves.map((shelf, i) => <Row key={i} shelf={shelf} onTab={shelf.tab && d.tabs.includes(shelf.tab) ? () => onTab(shelf.tab!) : undefined} />)}
    </div>
  )
}

/** One row that slides sideways, by wheel, touch or its two arrows. */
function Row({ shelf, onTab }: { shelf: Shelf; onTab?(): void }) {
  const t = useT()
  const items = useFiltered(shelf.items, true)
  const track = useRef<HTMLDivElement | null>(null)
  const [more, setMore] = useState({ left: false, right: false })
  const measure = () => {
    const el = track.current
    if (!el) return
    const left = el.scrollLeft > 4, right = el.scrollLeft + el.clientWidth < el.scrollWidth - 4
    setMore((was) => (was.left === left && was.right === right ? was : { left, right }))
  }
  const attach = useCallback((el: HTMLDivElement | null) => {
    track.current = el
    if (!el) return
    const watch = new ResizeObserver(measure)
    watch.observe(el)
    return () => watch.disconnect()
  }, [])
  if (items.length === 0) return null
  const slide = (way: 1 | -1) => track.current?.scrollBy({ left: way * track.current.clientWidth * 0.85, behavior: 'smooth' })
  const shorts = allShorts(items)
  const arrow = 'press grid size-7 place-items-center rounded-md text-muted hover:bg-fill hover:text-fg disabled:pointer-events-none disabled:opacity-30'
  const seeAll = 'press rounded-md px-2 py-1 text-[13px] font-semibold text-muted hover:bg-fill hover:text-fg'
  return (
    <section aria-label={shelf.title}>
      <header className="mb-3 flex items-center gap-1">
        <h2 className="mr-auto truncate font-display text-[18px] font-bold tracking-tight">{shelf.title}</h2>
        {shelf.list ? <a href={links.playlist(shelf.list)} className={seeAll}>{t('seeAll')}</a> : onTab && <button onClick={onTab} className={seeAll}>{t('seeAll')}</button>}
        {(more.left || more.right) && (
          <>
            <button aria-label={t('previous')} disabled={!more.left} onClick={() => slide(-1)} className={arrow}><Icon name="back" size={16} /></button>
            <button aria-label={t('nextVideo')} disabled={!more.right} onClick={() => slide(1)} className={arrow}><Icon name="chevronRight" size={16} /></button>
          </>
        )}
      </header>
      <div ref={attach} onScroll={measure} className="-m-1 flex snap-x scroll-px-1 gap-4 overflow-x-auto p-1 [scrollbar-width:none]">
        {items.map((item) => (
          <div key={keyOf(item)} className={`shrink-0 snap-start ${shorts ? 'w-[176px]' : 'w-[248px]'}`}>
            {shorts && item.kind === 'video' ? <ShortCard video={item} /> : <FeedCard item={item} />}
          </div>
        ))}
      </div>
    </section>
  )
}
