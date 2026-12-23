import { useLibrary } from '../../library/store'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { ClearHistory } from '../../ui/ClearHistory'
import { Icon, type IconName } from '../../ui/Icon'

/** History and Watch later, kept on this computer. */
export function LibraryPage() {
  const t = useT()
  const history = useLibrary((s) => s.history)
  const watchLater = useLibrary((s) => s.watchLater)
  return (
    <section className="flex flex-col gap-10">
      <header>
        <h1 className="font-display text-[22px] font-bold tracking-tight">{t('library')}</h1>
        <p className="mt-1 text-[13px] text-muted">{t('onThisComputer')}</p>
      </header>
      <Shelf icon="clock" title={t('watchLater')} empty={t('noWatchLater')} count={watchLater.length}>
        <FeedGrid items={watchLater} browsing />
      </Shelf>
      <Shelf icon="history" title={t('history')} empty={t('noHistory')} count={history.length} action={history.length > 0 && <ClearHistory />}>
        <FeedGrid items={history} browsing />
      </Shelf>
    </section>
  )
}

function Shelf({ icon, title, empty, count, action, children }: {
  icon: IconName; title: string; empty: string; count: number; action?: React.ReactNode; children: React.ReactNode
}) {
  return (
    <div className="flex flex-col gap-4">
      <h2 className="flex items-center gap-2.5 text-[17px] font-semibold">
        <Icon name={icon} size={20} className="text-muted" />{title}
        {count > 0 && <span className="text-[13px] font-medium text-muted">{count}</span>}
        <span className="ml-auto">{action}</span>
      </h2>
      {count === 0 ? <p className="rounded-3xl border border-line bg-card px-4 py-8 text-center text-[14px] text-muted">{empty}</p> : children}
    </div>
  )
}
