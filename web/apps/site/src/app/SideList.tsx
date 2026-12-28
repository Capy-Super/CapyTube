import { Link } from '@tanstack/react-router'
import { AnimatePresence, motion } from 'motion/react'
import { useState, type ReactNode } from 'react'
import type { Profile } from '@capytube/core'
import { useT, type Key } from '../i18n'
import { TOPICS, type Topic } from '../features/home'
import { Icon, type IconName } from '../ui/Icon'
import { useLibrary } from '../library/store'
import { useSettings, type SideGroup } from '../settings/store'
import { useAccount, useAccountChannels } from '../shared/youtube'

const item = 'group flex h-8 pointer-coarse:h-10 shrink-0 items-center gap-2.5 rounded-md px-2.5 text-[13.5px] text-fg/85 hover:bg-fill data-[status=active]:bg-fill data-[status=active]:font-semibold data-[status=active]:text-fg'
const square = 'group grid size-8 pointer-coarse:size-10 shrink-0 place-items-center rounded-md hover:bg-fill data-[status=active]:bg-fill'
const glyph = (name: IconName) => <Icon name={name} size={18} className="shrink-0 text-muted group-data-[status=active]:text-accent" />

/**
 * The side list, short as YouTube's: Home, Shorts, then three groups that open and close (and
 * stay so): "You", the subscribed channels (the account's, else this computer's) and Explore.
 * Nothing is listed twice: liked videos are among the playlists, your channel is behind your name.
 * The account and Settings share one row at its foot while the rest scrolls.
 * Where the window is narrow a rail of icons stands in for it, and the list opens over the page.
 */
export function SideList({ reloadHome }: { reloadHome(): void }) {
  const t = useT()
  const { available, profile, loading, signIn } = useAccount()
  const [over, setOver] = useState(false)
  return (
    <>
    <Rail reloadHome={reloadHome} onOpen={() => setOver(true)} />
    {over && <div className="fixed inset-0 z-30 bg-black/25 desk:hidden" onClick={() => setOver(false)} />}
    <nav onClick={(e) => (e.target as Element).closest('a') && setOver(false)} onKeyDown={(e) => e.key === 'Escape' && setOver(false)}
      className={`fixed bottom-2.5 left-2.5 top-[68px] z-30 flex w-[228px] flex-col rounded-3xl ${over ? 'glass-float max-desk:pop-in max-desk:w-[264px]' : 'glass-bar max-desk:hidden'}`} aria-label="CapyTube">
      <div className="quiet-scroll flex min-h-0 flex-1 flex-col gap-px overflow-y-auto pb-3 pl-2.5 pt-2.5">
        <Link to="/" activeOptions={{ exact: true, includeSearch: false }} onClick={reloadHome} className={item}>{glyph('home')}{t('home')}</Link>
        <Link to="/shorts" className={item}>{glyph('shorts')}{t('shorts')}</Link>

        {/* Signed in, the group's own page is what is kept on this computer; signed out, Watch later leads there. */}
        <Group name="you" icon="user" title={t('you')} to={profile ? '/library' : undefined}>
          <Link to="/history" className={item}>{glyph('history')}{t('history')}</Link>
          {profile && <Link to="/playlists" className={item}>{glyph('playlist')}{t('playlists')}</Link>}
          {profile
            ? <Link to="/playlist" search={{ list: 'WL' }} className={item}>{glyph('clock')}{t('watchLater')}</Link>
            : <Link to="/library" className={item}>{glyph('clock')}{t('watchLater')}</Link>}
        </Group>

        <Channels />

        <Group name="explore" icon="sparkle" title={t('explore')}>
          {(Object.keys(TOPICS) as Topic[]).map((topic) => (
            <Link key={topic} to="/explore/$topic" params={{ topic }} className={item}>{glyph(TOPICS[topic].icon)}{t(TOPICS[topic].label)}</Link>
          ))}
        </Group>
      </div>

      <div className="flex items-center gap-1 border-t border-line p-2.5">
        {available && !loading && (profile ? <Me profile={profile} /> : (
          <button onClick={signIn} className="btn min-w-0 flex-1">
            <Icon name="user" size={16} />{t('signIn')}
          </button>
        ))}
        {available
          ? <Link to="/settings" aria-label={t('settings')} title={t('settings')} className={`${square} ml-auto`}>{glyph('settings')}</Link>
          : <Link to="/settings" className={`${item} flex-1`}>{glyph('settings')}{t('settings')}</Link>}
      </div>
    </nav>
    </>
  )
}

/** The side list folded to its main places, for a narrow window: the top one opens all of it. */
function Rail({ reloadHome, onOpen }: { reloadHome(): void; onOpen(): void }) {
  const t = useT()
  const { profile } = useAccount()
  const place = 'group press grid size-11 shrink-0 place-items-center rounded-lg hover:bg-fill data-[status=active]:bg-fill'
  const icon = (name: IconName) => <Icon name={name} size={21} className="text-muted group-data-[status=active]:text-accent" />
  const named = (key: Key) => ({ 'aria-label': t(key), title: t(key), className: place })
  return (
    <nav aria-label={t('menu')} className="glass-bar fixed bottom-2.5 left-2.5 top-[68px] z-30 flex w-14 flex-col items-center gap-1 rounded-3xl py-1.5 desk:hidden">
      <button onClick={onOpen} aria-haspopup="true" {...named('menu')}>{icon('menu')}</button>
      <Link to="/" activeOptions={{ exact: true, includeSearch: false }} onClick={reloadHome} {...named('home')}>{icon('home')}</Link>
      <Link to="/shorts" {...named('shorts')}>{icon('shorts')}</Link>
      <Link to="/subscriptions" {...named('subscriptions')}>{icon('subscriptions')}</Link>
      <Link to="/history" {...named('history')}>{icon('history')}</Link>
      {profile ? <Link to="/playlists" {...named('playlists')}>{icon('playlist')}</Link> : <Link to="/library" {...named('watchLater')}>{icon('clock')}</Link>}
      <Link to="/settings" {...named('settings')} className={`${place} mt-auto`}>{icon('settings')}</Link>
    </nav>
  )
}

/** Who is signed in; leads to their own channel. */
function Me({ profile }: { profile: Profile }) {
  const t = useT()
  const inside = (
    <>
      {profile.photo ? <img src={profile.photo} alt="" className="size-7 shrink-0 rounded-full bg-fill" /> : glyph('user')}
      <span className="min-w-0 leading-tight">
        <span className="block truncate font-semibold text-fg">{profile.name}</span>
        {profile.handle && <span className="block truncate text-[12px] font-normal text-muted">{profile.handle}</span>}
      </span>
    </>
  )
  const row = `${item} h-11 min-w-0 flex-1 px-1.5`
  return profile.channelId ? <Link to="/channel/$id" params={{ id: profile.channelId }} title={t('yourChannel')} className={row}>{inside}</Link> : <Link to="/settings" className={row}>{inside}</Link>
}

/** A row that opens and closes the rows under it, joined to them by a thin line. With [to], the row is a page too and only its arrow opens. */
function Group({ name, icon, title, to, children }: { name: SideGroup; icon: IconName; title: string; to?: '/library' | '/subscriptions'; children: ReactNode }) {
  const t = useT()
  const closed = useSettings((s) => s.closedGroups)
  const update = useSettings((s) => s.update)
  const open = !closed.includes(name)
  const toggle = () => update({ closedGroups: open ? [...closed, name] : closed.filter((g) => g !== name) })
  const arrow = <Icon name="chevronDown" size={16} className={`shrink-0 text-muted transition-transform duration-200 ${open ? 'rotate-180' : ''}`} />
  return (
    <div className="mt-1 flex shrink-0 flex-col">
      {to ? (
        <div className="flex items-center gap-px">
          <Link to={to} className={`${item} min-w-0 flex-1`}>{glyph(icon)}{title}</Link>
          <button onClick={toggle} aria-expanded={open} aria-label={t(open ? 'closeGroup' : 'openGroup', title)} className={square}>{arrow}</button>
        </div>
      ) : (
        <button onClick={toggle} aria-expanded={open} className={`${item} pr-2`}>{glyph(icon)}<span className="flex-1 text-left">{title}</span>{arrow}</button>
      )}
      <AnimatePresence initial={false}>
        {open && (
          <motion.div initial={{ height: 0, opacity: 0 }} animate={{ height: 'auto', opacity: 1 }} exit={{ height: 0, opacity: 0 }} transition={{ duration: 0.2, ease: [0.2, 0.8, 0.2, 1] }}
            className="relative overflow-hidden">
            <span aria-hidden="true" className="absolute bottom-4 left-[18px] top-0 w-2 rounded-bl-lg border-b border-l border-line" />
            <div className="flex flex-col gap-px pl-7 pt-px">{children}</div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

const SHOWN = 7

/** Subscribed channels: the account's (with a dot for new videos), else the ones kept on this computer. */
function Channels() {
  const t = useT()
  const { profile } = useAccount()
  const local = useLibrary((s) => s.subscriptions)
  const fromAccount = useAccountChannels()
  const channels = profile ? fromAccount.data ?? [] : local
  const [all, setAll] = useState(false)
  if (channels.length === 0) return <Link to="/subscriptions" className={`${item} mt-1`}>{glyph('subscriptions')}{t('subscriptions')}</Link>
  return (
    <Group name="subscriptions" icon="subscriptions" title={t('subscriptions')} to="/subscriptions">
      {(all ? channels : channels.slice(0, SHOWN)).map((c) => (
        <Link key={c.id} to="/channel/$id" params={{ id: c.id }} className={item}>
          {c.avatar ? <img src={c.avatar} alt="" loading="lazy" className="size-5 shrink-0 rounded-full bg-fill" />
            : <span className="grid size-5 shrink-0 place-items-center rounded-full bg-accent-soft text-[10px] font-bold text-on-accent-soft">{c.name[0]}</span>}
          <span className="min-w-0 flex-1 truncate">{c.name}</span>
          {'fresh' in c && Boolean(c.fresh) && <span className="size-1.5 shrink-0 rounded-full bg-accent" aria-label={t('newVideos')} />}
        </Link>
      ))}
      {channels.length > SHOWN && (
        <button onClick={() => setAll(!all)} className={item}>
          <Icon name="chevronDown" size={18} className={`shrink-0 transition-transform ${all ? 'rotate-180' : ''}`} />{t(all ? 'showFewer' : 'showMore')}
        </button>
      )}
    </Group>
  )
}
