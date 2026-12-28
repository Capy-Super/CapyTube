import { Link, Outlet, useRouterState } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { motion } from 'motion/react'
import { useEffect, useState } from 'react'
import { SearchButton } from '../features/search'
import { SideList } from './SideList'
import { UpdateNotice } from './UpdateNotice'
import { Toast } from './Toast'
import { useT } from '../i18n'
import { Icon } from '../ui/Icon'
import { Logo } from '../ui/Logo'
import { PageError } from '../ui/Message'
import { isDesktop, windowAction } from '../platform'

/**
 * The frame around every page, made for a computer screen (the site needs the bridge extension,
 * so it is never used on a phone): the logo in the corner, search and the window's three buttons
 * along the top (and Back, while watching) with no bar or box behind them; under the logo a glass side panel with the
 * pages, Settings at its foot. The watch page gets the whole width, without the panel. Home again,
 * or the logo, loads Home anew.
 * In CapyTube Desktop the empty parts of the top are also the window's title bar: drag them.
 */
export function Shell() {
  const t = useT()
  // Read again on every move. The router's own count misses plain links (#/watch?v=…), the browser's does not.
  useRouterState({ select: (s) => s.location.href })
  const canGoBack = (window as { navigation?: { canGoBack: boolean } }).navigation?.canGoBack ?? true
  const path = useRouterState({ select: (s) => s.location.pathname })
  const query = useRouterState({ select: (s) => (s.location.search as { q?: string }).q ?? '' })
  const client = useQueryClient()
  const loadingHome = client.isFetching({ queryKey: ['home'] }) > 0
  const reloadHome = () => void client.resetQueries({ queryKey: ['home'] })
  // The watch page takes the whole width; Shorts keep the side list, as the owner asked.
  const watching = path === '/watch'
  // Both fill the window's height exactly, so no space under them.
  const fitted = watching || path === '/shorts'

  return (
    <div className="min-h-dvh">
      {!watching && <SideList reloadHome={reloadHome} />}

      <div className="fade-top pointer-events-none fixed inset-x-0 top-0 z-10 h-[84px]" />
      <header data-tauri-drag-region className={`fixed right-0 top-0 z-20 flex h-[68px] items-center justify-center ${watching ? 'left-0' : 'left-0 desk:left-[244px]'}`}>
        {watching && (
          <button onClick={() => window.history.back()} disabled={!canGoBack} aria-label={t('back')} title={t('back')}
            className="press absolute left-[152px] grid size-9 place-items-center rounded-lg hover:bg-fill disabled:opacity-35">
            <Icon name="back" size={18} />
          </button>
        )}
        <SearchButton query={path === '/search' ? query : ''} />
        {isDesktop && <WindowButtons />}
      </header>

      {/* On its own in the corner, at the same place on every page. */}
      <div data-tauri-drag-region className="fixed left-0 top-0 z-30 flex h-[68px] items-center pl-6">
        <Link to="/" onClick={reloadHome} aria-label={t('reload')} className="press flex items-center gap-2">
          <Logo size={26} spinning={loadingHome} />
          <span className="font-display text-[16px] font-bold tracking-tight">CapyTube</span>
        </Link>
      </div>

      <UpdateNotice />
      <Toast />
      <main className={`pt-[76px] ${watching ? 'px-6' : 'pl-[82px] pr-6 desk:pl-[256px]'} ${fitted ? '' : 'pb-16'}`}>
        {/* Each page fades in; going from one video to the next keeps the player in place. */}
        <motion.div key={path} initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ duration: 0.18 }}>
          <Outlet />
        </motion.div>
      </main>
    </div>
  )
}

/** When the frame itself breaks: the window can still be moved and closed. */
export function BrokenShell({ reset }: { reset(): void }) {
  return (
    <>
      <header data-tauri-drag-region className="fixed inset-x-0 top-0 flex h-[68px] items-center">{isDesktop && <WindowButtons />}</header>
      <PageError reset={reset} />
    </>
  )
}

const LIGHTS = [
  { label: 'windowMinimize', does: 'minimize', color: '#febc2e', glyph: 'M4.4 7.5h6.2' },
  { label: 'windowMaximize', does: 'maximize', color: '#28c840', glyph: 'M5 5h5v5H5z' },
  { label: 'windowClose', does: 'close', color: '#ff5f57', glyph: 'M5 5l5 5M10 5l-5 5' },
] as const

/**
 * Minimize, maximize and close: a Mac's dots where Windows keeps its buttons, Close in the corner.
 * Their signs are always drawn, with a name under the pointer, since not everyone knows the dots
 * by colour. Paler while another window is in front.
 */
function WindowButtons() {
  const t = useT()
  const [front, setFront] = useState(true)
  useEffect(() => {
    const change = () => setFront(document.hasFocus())
    window.addEventListener('focus', change)
    window.addEventListener('blur', change)
    return () => { window.removeEventListener('focus', change); window.removeEventListener('blur', change) }
  }, [])
  return (
    <div className={`absolute right-3 flex transition-opacity hover:opacity-100 ${front ? '' : 'opacity-50'}`}>
      {LIGHTS.map(({ label, does, color, glyph }) => (
        <button key={does} aria-label={t(label)} title={t(label)} onClick={() => void windowAction(does)} className="press grid size-8 place-items-center rounded-lg hover:bg-fill pointer-coarse:size-10">
          <svg width={16} height={16} viewBox="0 0 15 15" aria-hidden="true" fill="none" stroke="rgb(0 0 0 / 0.68)" strokeWidth={1.4} strokeLinecap="round" strokeLinejoin="round"
            className="rounded-full shadow-[inset_0_0_0_0.5px_rgb(0_0_0/0.22)]" style={{ background: color }}>
            <path d={glyph} />
          </svg>
        </button>
      ))}
    </div>
  )
}
