import { useT } from '../i18n'

/** A quiet line in the middle of an empty page, with an optional way to try again. */
export function Message({ text, onRetry }: { text: string; onRetry?: () => void }) {
  const t = useT()
  return (
    <div className="flex flex-col items-center gap-4 py-24 text-center text-muted">
      <p className="max-w-md text-[15px]">{text}</p>
      {onRetry && (
        <button onClick={onRetry} className="press rounded-full bg-accent-soft px-5 py-2 text-sm font-semibold text-on-accent-soft">
          {t('retry')}
        </button>
      )}
    </div>
  )
}
