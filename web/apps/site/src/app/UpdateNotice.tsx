import { useEffect } from 'react'
import { useT } from '../i18n'
import { Logo } from '../ui/Logo'
import { useUpdater } from '../shared/update'
import { updates } from '../platform'

const EVERY = 6 * 60 * 60 * 1000

/**
 * CapyTube Desktop looks for a new version a little after it opens and every six hours; when one
 * is out, a glass card in the corner offers it, and shows the download while it installs.
 */
export function UpdateNotice() {
  const t = useT()
  const { status, update, progress, dismissed, check, install, dismiss } = useUpdater()
  useEffect(() => {
    if (!updates) return
    const first = setTimeout(() => void check(true), 4000)
    const again = setInterval(() => void check(true), EVERY)
    return () => { clearTimeout(first); clearInterval(again) }
  }, [check])
  const busy = status === 'downloading' || status === 'restarting'
  if (!update || (dismissed && !busy) || !['available', 'downloading', 'restarting', 'failed'].includes(status)) return null
  return (
    <div role="status" className="pop-in glass-strong fixed bottom-6 right-6 z-40 flex w-[360px] flex-col gap-3 rounded-3xl p-4">
      <div className="flex items-center gap-3">
        <Logo size={40} spinning={busy} />
        <div className="min-w-0">
          <p className="text-[15px] font-semibold">{t('updateReady', update.version)}</p>
          <p className="text-[12.5px] text-muted">{status === 'failed' ? t('updateFailed') : busy ? t(status === 'restarting' ? 'updateRestarting' : 'updateDownloading', Math.round(progress * 100)) : t('updateAbout')}</p>
        </div>
      </div>
      {update.body && !busy && <p className="line-clamp-3 whitespace-pre-line text-[13px] text-muted">{update.body}</p>}
      {busy ? (
        <div className="h-1.5 overflow-hidden rounded-full bg-fill"><div className="h-full rounded-full bg-accent transition-[width] duration-300" style={{ width: `${Math.max(4, progress * 100)}%` }} /></div>
      ) : (
        <div className="flex gap-2">
          <button onClick={dismiss} className="press h-9 flex-1 rounded-full bg-fill text-[13.5px] font-semibold hover:bg-[var(--line)]">{t('later')}</button>
          <button onClick={() => void install()} className="press h-9 flex-1 rounded-full bg-accent text-[13.5px] font-semibold text-white">{t('updateNow')}</button>
        </div>
      )}
    </div>
  )
}
