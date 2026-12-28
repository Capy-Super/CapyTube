import { useQuery } from '@tanstack/react-query'
import { useNavigate } from '@tanstack/react-router'
import { AnimatePresence, motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import { suggestions } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useT } from '../../i18n'
import { Icon } from '../../ui/Icon'
import { useSettings } from '../../settings/store'

/**
 * Search as in the CapyTube app: a quiet field in the top bar, its words in the middle as in Safari; pressed (or "/"), the page blurs
 * behind liquid glass and the field opens over it, with recent searches and YouTube's suggestions.
 */
export function SearchButton({ query = '' }: { query?: string }) {
  const t = useT()
  const [open, setOpen] = useState(false)
  useEffect(() => {
    const jump = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement
      if (e.key !== '/' || e.ctrlKey || e.metaKey || target.isContentEditable || ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return
      e.preventDefault()
      setOpen(true)
    }
    window.addEventListener('keydown', jump)
    return () => window.removeEventListener('keydown', jump)
  }, [])
  return (
    <>
      <button onClick={() => setOpen(true)} aria-label={t('search')} aria-haspopup="dialog"
        className="search-field group relative flex h-9 w-[min(440px,40vw)] items-center justify-center gap-2 rounded-2xl px-9 text-[13.5px] text-muted">
        <Icon name="search" size={15} className="shrink-0" />
        <span className={`min-w-0 truncate ${query ? 'font-medium text-fg' : ''}`}>{query || t('searchHint')}</span>
        <kbd className="absolute right-3.5 font-sans text-[12.5px] opacity-0 transition-opacity duration-150 group-hover:opacity-80">/</kbd>
      </button>
      {/* On <body>: the top bar's own blur would otherwise hold the layer inside the bar. */}
      {createPortal(<AnimatePresence>{open && <SearchOverlay key="search" initial={query} onClose={() => setOpen(false)} />}</AnimatePresence>, document.body)}
    </>
  )
}

function SearchOverlay({ initial, onClose }: { initial: string; onClose(): void }) {
  const t = useT()
  const yt = useYouTube()
  const navigate = useNavigate()
  const { searches, addSearch, removeSearch } = useSettings()
  const [text, setText] = useState(initial)
  const [typed, setTyped] = useState(initial)
  // The row picked with ↑ ↓; typing starts over.
  const [pick, setPick] = useState({ for: initial, at: -1 })
  const picked = pick.for === text ? pick.at : -1
  const setPicked = (at: number) => setPick({ for: text, at })
  useEffect(() => {
    const timer = setTimeout(() => setTyped(text), 160)
    return () => clearTimeout(timer)
  }, [text])
  const { data: hints = [] } = useQuery({ queryKey: ['suggest', typed], queryFn: () => suggestions(yt, typed), enabled: typed.trim().length > 0, staleTime: 60_000 })
  // Recent searches first (those that match what is typed), then YouTube's.
  const recent = searches.filter((s) => s.toLowerCase().includes(text.trim().toLowerCase())).slice(0, text.trim() ? 3 : 10)
  const rows = [...recent.map((s) => ({ text: s, recent: true })), ...(text.trim() ? hints.filter((h) => !recent.includes(h)).slice(0, 9) : []).map((s) => ({ text: s, recent: false }))]

  function submit(query: string) {
    const q = query.trim()
    if (!q) return
    addSearch(q)
    onClose()
    void navigate({ to: '/search', search: { q } })
  }

  return (
    <motion.div role="dialog" aria-modal="true" aria-label={t('search')} className="fixed inset-0 z-50 flex justify-center px-8 pt-[12vh]"
      initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.22 }}
      onPointerDown={(e) => e.target === e.currentTarget && onClose()}
      onKeyDown={(e) => {
        if (e.key === 'Escape') onClose()
        else if (e.key === 'ArrowDown' && rows.length) { e.preventDefault(); setPicked((picked + 1) % rows.length) }
        else if (e.key === 'ArrowUp' && rows.length) { e.preventDefault(); setPicked(picked <= 0 ? rows.length - 1 : picked - 1) }
      }}>
      {/* The page stays where it was, blurred and dimmed under the glass. */}
      <div className="search-veil pointer-events-none absolute inset-0" />
      <motion.form role="search" className="relative flex h-fit w-full max-w-[620px] flex-col gap-3"
        initial={{ y: -18, scale: 0.97 }} animate={{ y: 0, scale: 1 }} exit={{ y: -12, scale: 0.98 }} transition={{ type: 'spring', stiffness: 420, damping: 34 }}
        onSubmit={(e) => { e.preventDefault(); submit(picked >= 0 ? rows[picked]!.text : text) }}>
        <label className="glass-float flex h-14 items-center gap-3 rounded-3xl pl-4 pr-2.5">
          <Icon name="search" size={20} className="shrink-0 text-muted" />
          <input autoFocus value={text} onChange={(e) => setText(e.target.value)} placeholder={t('searchHint')} aria-label={t('search')} enterKeyHint="search"
            onFocus={(e) => e.currentTarget.select()}
            className="min-w-0 flex-1 bg-transparent text-[19px] font-medium outline-none placeholder:font-normal placeholder:text-muted focus-visible:outline-none" />
          {text && (
            <button type="button" onClick={() => setText('')} aria-label={t('clear')} className="press grid size-8 place-items-center rounded-md text-muted hover:bg-fill hover:text-fg">
              <Icon name="close" size={18} />
            </button>
          )}
          <kbd className="mr-1.5 pointer-coarse:hidden rounded-md border border-line px-1.5 py-0.5 text-[11px] font-medium text-muted">Esc</kbd>
        </label>
        {rows.length > 0 && (
          <motion.ul layout className="glass-float overflow-hidden rounded-3xl p-1.5" initial={{ opacity: 0, y: -6 }} animate={{ opacity: 1, y: 0 }}>
            {rows.map((row, i) => (
              <li key={`${row.recent}:${row.text}`} className={`group flex items-center rounded-md ${picked === i ? 'bg-fill' : 'hover:bg-fill'}`}>
                <button type="button" onClick={() => submit(row.text)} className="flex min-w-0 flex-1 items-center gap-3 px-3 py-2 text-left text-[14.5px]">
                  <Icon name={row.recent ? 'history' : 'search'} size={16} className="shrink-0 text-muted" />
                  <span className="truncate">{row.text}</span>
                </button>
                {row.recent && (
                  <button type="button" onClick={() => removeSearch(row.text)} aria-label={t('remove')}
                    className="mr-1.5 grid size-7 place-items-center rounded-md text-muted opacity-0 hover:bg-[var(--line)] hover:text-fg group-hover:opacity-100 any-pointer-coarse:opacity-100">
                    <Icon name="close" size={15} />
                  </button>
                )}
                <button type="button" onClick={() => setText(row.text)} aria-label={t('fillIn')}
                  className="mr-1.5 grid size-7 place-items-center rounded-md text-muted opacity-0 hover:bg-[var(--line)] hover:text-fg group-hover:opacity-100 any-pointer-coarse:opacity-100">
                  <Icon name="up" size={15} className="-rotate-45" />
                </button>
              </li>
            ))}
          </motion.ul>
        )}
      </motion.form>
    </motion.div>
  )
}
