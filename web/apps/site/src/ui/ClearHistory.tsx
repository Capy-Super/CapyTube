import { useRef } from 'react'
import { useLibrary } from '../library/store'
import { useT } from '../i18n'
import { Icon } from './Icon'

/** Clears this computer's watch history, after asking. */
export function ClearHistory() {
  const t = useT()
  const empty = useLibrary((s) => s.history.length === 0)
  const clear = useLibrary((s) => s.clearHistory)
  const dialog = useRef<HTMLDialogElement>(null)
  return (
    <>
      <button disabled={empty} onClick={() => dialog.current?.showModal()} className="btn"><Icon name="trash" size={15} />{t('clear')}</button>
      {/* A press on the shade around it closes it, as Escape does. */}
      <dialog ref={dialog} aria-label={t('clearHistory')} onClick={(e) => e.target === dialog.current && dialog.current.close()} className="glass-float fixed m-auto w-[320px] rounded-3xl text-fg">
        <div className="flex flex-col gap-4 p-5 text-center">
          <p className="text-[14px] font-semibold leading-snug">{t('clearHistoryAsk')}</p>
          <div className="flex gap-2">
            <button className="btn flex-1" onClick={() => dialog.current?.close()}>{t('cancel')}</button>
            <button className="btn btn-danger flex-1" onClick={() => { clear(); dialog.current?.close() }}>{t('clear')}</button>
          </div>
        </div>
      </dialog>
    </>
  )
}
