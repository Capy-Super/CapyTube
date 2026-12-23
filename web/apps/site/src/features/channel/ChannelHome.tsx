import type { ChannelDetails, ChannelTab, Shelf } from '@capytube/core'
import { useT } from '../../i18n'
import { VideoCard } from '../../ui/Cards'
import { links } from '../../ui/links'
import { Slider } from '../../ui/Slider'

/** A channel's Home: the video it opens with, then its rows. */
export function ChannelHome({ details: d, onTab }: { details: ChannelDetails; onTab(tab: ChannelTab): void }) {
  const t = useT()
  const seeAll = 'press rounded-md px-2 py-1 text-[13px] font-semibold text-muted hover:bg-fill hover:text-fg'
  const action = ({ list, tab }: Shelf) =>
    list ? <a href={links.playlist(list)} className={seeAll}>{t('seeAll')}</a>
      : tab && d.tabs.includes(tab) && <button onClick={() => onTab(tab)} className={seeAll}>{t('seeAll')}</button>
  return (
    <div className="flex flex-col gap-9">
      {d.featured && <VideoCard video={{ ...d.featured, channel: d.channel }} layout="rows" />}
      {d.shelves.map((shelf, i) => <Slider key={i} title={shelf.title} items={shelf.items} browsing action={action(shelf)} />)}
    </div>
  )
}
