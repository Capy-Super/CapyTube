import type { ReactNode } from 'react'
import { useT } from '../i18n'

/** The foot of a growing list: [skeleton] while more loads, or a way to try again when it could not. */
export function FeedEnd({ feed: { sentinel, isFetchingNextPage, moreFailed, fetchNextPage }, skeleton }: {
  feed: { sentinel(el: HTMLElement | null): void; isFetchingNextPage: boolean; moreFailed: boolean; fetchNextPage(): unknown }
  skeleton: ReactNode
}) {
  const t = useT()
  return (
    <div ref={sentinel} className="mt-6 empty:mt-0">
      {isFetchingNextPage ? skeleton : moreFailed && (
        <div role="alert" className="flex items-center justify-center gap-4 py-6 text-[14px] text-muted">
          {t('moreError')}
          <button className="btn" onClick={() => void fetchNextPage()}>{t('retry')}</button>
        </div>
      )}
    </div>
  )
}
