import { useLibrary } from '../../library/store'
import { useT } from '../../i18n'
import { FeedGrid } from '../../ui/Cards'
import { Icon, type IconName } from '../../ui/Icon'

/** History and Watch later, kept on this computer. */
export function LibraryPage() {
  const t = useT()
  const { history, watchLater, clearHistory } = useLibrary()
  return (
    <section className="flex flex-col gap-10">
      <header>
        <h1 className="font-display text-[22px] font-bold tracking-tight">{t('library')}</h1>
        <p className="mt-1 text-[13px] text-muted">{t('onThisComputer')}</p>
      </header>
      <Shelf icon="clock" title={t('watchLater')} empty={t('noWatchLater')} count={watchLater.length}>
        <FeedGrid items={watchLater} browsing />
      </Shelf>
      <Shelf icon="history" title={t('history')} empty={t('noHistory')} count={history.length}
        action={history.length > 0 && (
          <button onClick={clearHistory} className="press flex h-8 items-center gap-1.5 rounded-full px-3 text-[13px] font-semibold text-muted hover:bg-fill hover:text-fg">
            <Icon name="trash" size={16} />{t('clearHistory')}
          </button>
        )}>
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
        <Icon name={icon} size={20} className="text-accent" />{title}
        {count > 0 && <span className="text-[13px] font-medium text-muted">{count}</span>}
        <span className="ml-auto">{action}</span>
      </h2>
      {count === 0 ? <p className="rounded-xl bg-fill px-4 py-6 text-center text-[14px] text-muted">{empty}</p> : children}
    </div>
  )
}
