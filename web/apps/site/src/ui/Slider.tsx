import type { ReactNode } from 'react'
import type { FeedItem } from '@capytube/core'
import { useT } from '../i18n'
import { allShorts, FeedCard, keyOf, ShortCard, useFiltered } from './Cards'
import { Icon } from './Icon'
import { useSlide } from './useSlide'

/** The two arrows of a track, gone when everything fits. */
export function Arrows({ more, slide }: Pick<ReturnType<typeof useSlide>, 'more' | 'slide'>) {
  const t = useT()
  if (!more.left && !more.right) return null
  const arrow = 'press grid size-7 shrink-0 place-items-center rounded-md text-muted hover:bg-fill hover:text-fg disabled:pointer-events-none disabled:opacity-30'
  return (
    <>
      <button aria-label={t('previous')} disabled={!more.left} onClick={() => slide(-1)} className={arrow}><Icon name="back" size={16} /></button>
      <button aria-label={t('nextVideo')} disabled={!more.right} onClick={() => slide(1)} className={arrow}><Icon name="chevronRight" size={16} /></button>
    </>
  )
}

/** One row of cards that slides sideways, by wheel, touch or its two arrows. */
export function Slider({ title, items, browsing, action }: { title: string; items: FeedItem[]; browsing?: boolean; action?: ReactNode }) {
  const shown = useFiltered(items, browsing)
  const { attach, measure, more, slide } = useSlide()
  if (shown.length === 0) return null
  const shorts = allShorts(shown)
  return (
    <section aria-label={title} className="min-w-0">
      <header className="mb-3 flex items-center gap-1">
        <h2 className="mr-auto truncate font-display text-[18px] font-bold tracking-tight">{title}</h2>
        {action}
        <Arrows more={more} slide={slide} />
      </header>
      <div ref={attach} onScroll={measure} className="-mx-1 -mb-1 -mt-2 flex snap-x scroll-px-1 gap-4 overflow-x-auto px-1 pb-1 pt-2 [scrollbar-width:none]">
        {shown.map((item) => (
          <div key={keyOf(item)} className={`shrink-0 snap-start ${shorts ? 'w-[176px]' : 'w-[248px]'}`}>
            {shorts && item.kind === 'video' ? <ShortCard video={item} /> : <FeedCard item={item} />}
          </div>
        ))}
      </div>
    </section>
  )
}
