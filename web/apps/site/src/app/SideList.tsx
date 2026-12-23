import { Link } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { guideChannels } from '@capytube/youtube'
import { useT } from '../i18n'
import { TOPICS, type Topic } from '../features/home'
import { Icon, type IconName } from '../ui/Icon'
import { useLibrary } from '../library/store'
import { useAccount, useYouTube } from '../shared/youtube'

const item = 'group flex h-8 shrink-0 items-center gap-2.5 rounded-md px-2.5 text-[13.5px] text-fg/85 hover:bg-fill data-[status=active]:bg-fill data-[status=active]:font-semibold data-[status=active]:text-fg'
const glyph = (name: IconName) => <Icon name={name} size={18} className="shrink-0 text-muted group-data-[status=active]:text-accent" />

/**
 * The side list, in YouTube's order: the main pages; "You" (your channel, history, playlists,
 * watch later, liked videos); the subscribed channels (the account's, else this computer's);
 * Explore. The account and Settings stay at its foot while the rest scrolls.
 */
export function SideList({ reloadHome }: { reloadHome(): void }) {
  const t = useT()
  const { available, profile, loading, signIn } = useAccount()
  return (
    <nav className="glass-bar fixed bottom-2.5 left-2.5 top-[68px] z-30 flex w-[228px] flex-col rounded-3xl" aria-label="CapyTube">
      <div className="quiet-scroll flex min-h-0 flex-1 flex-col gap-px overflow-y-auto pb-3 pl-2.5 pt-2.5">
        <Link to="/" activeOptions={{ exact: true }} onClick={reloadHome} className={item}>{glyph('home')}{t('home')}</Link>
        <Link to="/shorts" className={item}>{glyph('shorts')}{t('shorts')}</Link>
        <Link to="/subscriptions" className={item}>{glyph('subscriptions')}{t('subscriptions')}</Link>

        <Section title={t('you')} to="/library">
          {profile?.channelId && <Link to="/channel/$id" params={{ id: profile.channelId }} className={item}>{glyph('user')}{t('yourChannel')}</Link>}
          <Link to="/history" className={item}>{glyph('history')}{t('history')}</Link>
          {profile && <Link to="/playlists" className={item}>{glyph('playlist')}{t('playlists')}</Link>}
          {profile
            ? <Link to="/playlist" search={{ list: 'WL' }} className={item}>{glyph('clock')}{t('watchLater')}</Link>
            : <Link to="/library" className={item}>{glyph('clock')}{t('watchLater')}</Link>}
          {profile && <Link to="/playlist" search={{ list: 'LL' }} className={item}>{glyph('like')}{t('likedVideos')}</Link>}
        </Section>

        <Channels />

        <Section title={t('explore')}>
          {(Object.keys(TOPICS) as Topic[]).map((topic) => (
            <Link key={topic} to="/explore/$topic" params={{ topic }} className={item}>{glyph(TOPICS[topic].icon)}{t(TOPICS[topic].label)}</Link>
          ))}
        </Section>
      </div>

      <div className="flex flex-col gap-px border-t border-line p-2.5">
        {available && !loading && (profile ? (
          <Link to="/settings" className={`${item} h-11`} title={profile.handle ?? profile.name}>
            {profile.photo ? <img src={profile.photo} alt="" className="size-7 rounded-full bg-fill" /> : glyph('user')}
            <span className="min-w-0 leading-tight">
              <span className="block truncate font-semibold text-fg">{profile.name}</span>
              {profile.handle && <span className="block truncate text-[12px]">{profile.handle}</span>}
            </span>
          </Link>
        ) : (
          <button onClick={signIn} className="btn mb-1.5">
            <Icon name="user" size={16} />{t('signIn')}
          </button>
        ))}
        <Link to="/settings" className={item}>{glyph('settings')}{t('settings')}</Link>
      </div>
    </nav>
  )
}

function Section({ title, to, children }: { title: string; to?: '/library' | '/subscriptions'; children: ReactNode }) {
  const heading = 'flex h-6 items-center gap-0.5 px-2.5 text-[11.5px] font-semibold text-muted'
  return (
    <div className="mt-4 flex flex-col gap-px">
      {to ? <Link to={to} className={`${heading} w-fit rounded-md hover:text-fg`}>{title}<Icon name="chevronRight" size={12} /></Link> : <h2 className={heading}>{title}</h2>}
      {children}
    </div>
  )
}

const SHOWN = 7

/** Subscribed channels: the account's (with a dot for new videos), else the ones kept on this computer. */
function Channels() {
  const t = useT()
  const yt = useYouTube()
  const { profile } = useAccount()
  const local = useLibrary((s) => s.subscriptions)
  const fromAccount = useQuery({ queryKey: ['guide-channels'], queryFn: () => guideChannels(yt), enabled: Boolean(profile), staleTime: 10 * 60_000 })
  const channels = profile ? fromAccount.data ?? [] : local
  const [all, setAll] = useState(false)
  if (channels.length === 0) return null
  return (
    <Section title={t('subscriptions')} to="/subscriptions">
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
    </Section>
  )
}
