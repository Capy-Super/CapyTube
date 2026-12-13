import { Link, Outlet, useRouterState } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { motion } from 'motion/react'
import { SearchButton } from '../features/search'
import { SideList } from './SideList'
import { UpdateNotice } from './UpdateNotice'
import { useT } from '../i18n'
import { Icon } from '../ui/Icon'
import { Logo } from '../ui/Logo'
import { isDesktop, windowAction } from '../platform'



/**
 * The frame around every page, made for a computer screen (the site needs the bridge extension,
 * so it is never used on a phone): a quiet top bar with the logo and search, and a side list of
 * pages with Settings at its foot (the owner wants nothing in the top right but the window). The watch page gets the whole width. Home again, or the logo, loads Home anew.
 * In CapyTube Desktop the top bar is also the window's title bar: drag it, and its own buttons.
 */
export function Shell() {
  const t = useT()
  const path = useRouterState({ select: (s) => s.location.pathname })
  const query = useRouterState({ select: (s) => (s.location.search as { q?: string }).q ?? '' })
  const client = useQueryClient()
  const loadingHome = client.isFetching({ queryKey: ['home'] }) > 0
  const reloadHome = () => path === '/' && void client.resetQueries({ queryKey: ['home'] })
  // The watch page takes the whole width; Shorts keep the side list, as the owner asked.
  const watching = path === '/watch'
  // Both fill the window's height exactly, so no space under them.
  const fitted = watching || path === '/shorts'

  return (
    <div className="min-h-dvh">
      <header data-tauri-drag-region className={`bar fixed inset-x-0 top-0 z-20 grid h-16 grid-cols-[232px_minmax(0,1fr)_232px] items-center pl-5 ${isDesktop ? 'pr-2' : 'pr-5'}`}>
        <Link to="/" onClick={reloadHome} aria-label={t('reload')} className="press flex w-fit items-center gap-2.5 rounded-xl">
          <Logo size={30} spinning={loadingHome} />
          <span className="font-display text-[19px] font-bold tracking-tight">CapyTube</span>
        </Link>
        <div data-tauri-drag-region className="flex justify-center">
          <SearchButton query={path === '/search' ? query : ''} />
        </div>
        <div data-tauri-drag-region className="flex items-center justify-end">
          {isDesktop && <WindowButtons />}
        </div>
      </header>

      {!watching && (
        <SideList reloadHome={reloadHome} />
      )}

      <UpdateNotice />
      <main className={`pt-[88px] ${watching ? 'px-8' : 'pl-[256px] pr-8'} ${fitted ? '' : 'pb-16'}`}>
        {/* Each page rises in softly; going from one video to the next keeps the player in place. */}
        <motion.div key={path} initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: 0.28, ease: [0.2, 0.8, 0.2, 1] }}>
          <Outlet />
        </motion.div>
      </main>
    </div>
  )
}

/** Minimize, maximize and close, drawn by CapyTube Desktop itself. */
function WindowButtons() {
  const button = 'grid size-9 place-items-center rounded-lg text-muted transition-colors hover:bg-fill hover:text-fg'
  return (
    <div className="flex items-center gap-0.5">
      <button aria-label="Minimize" className={button} onClick={() => void windowAction('minimize')}><Icon name="minimize" size={16} /></button>
      <button aria-label="Maximize" className={button} onClick={() => void windowAction('maximize')}><Icon name="maximize" size={14} /></button>
      <button aria-label="Close" className={`${button} hover:bg-red-500 hover:text-white`} onClick={() => void windowAction('close')}><Icon name="close" size={16} /></button>
    </div>
  )
}
