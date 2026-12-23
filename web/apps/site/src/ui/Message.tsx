import { useT } from '../i18n'

/** A quiet line in the middle of an empty page, with an optional way to try again. */
export function Message({ text, onRetry }: { text: string; onRetry?: () => void }) {
  const t = useT()
  return (
    <div className="flex flex-col items-center gap-4 py-24 text-center text-muted">
      <p className="max-w-md text-[15px]">{text}</p>
      {onRetry && (
        <button onClick={onRetry} className="btn">
          {t('retry')}
        </button>
      )}
    </div>
  )
}

/** What shows when a page breaks: the frame around it stays, and the page can be drawn again. */
export function PageError({ reset }: { reset(): void }) {
  const t = useT()
  return <Message text={t('pageError')} onRetry={reset} />
}
