import { Link } from '@tanstack/react-router'
import { useEffect, useState, type ReactNode } from 'react'
import type { SegmentCategory } from '@capytube/youtube'
import { useSettings, type Language, type Prefs, type Theme } from '../../settings/store'
import { useLibrary } from '../../library/store'
import { useT, type Key } from '../../i18n'
import { Segmented } from '../../ui/Segmented'
import { Icon, type IconName } from '../../ui/Icon'
import { Logo } from '../../ui/Logo'
import { useAccount } from '../../shared/youtube'
import { useUpdater } from '../../shared/update'
import { updates } from '../../platform'

/** Settings in YouTube's order; CapyTube's own come on a page of their own, as in the app. */
export function SettingsPage() {
  const t = useT()
  const s = useSettings()
  const clearHistory = useLibrary((l) => l.clearHistory)
  const historyCount = useLibrary((l) => l.history.length)
  return (
    <section className="mx-auto flex w-full max-w-[1280px] flex-col gap-7">
      <h1 className="font-display text-[26px] font-bold tracking-tight">{t('settings')}</h1>
      <Columns>
        <div className="flex flex-col gap-7">
          <AccountGroup />
          <Group title={t('general')}>
            <Row icon="sparkle" label={t('theme')}>
              <Segmented<Theme>
                label={t('theme')}
                value={s.theme}
                onChange={s.setTheme}
                options={[
                  { value: 'auto', label: t('themeAuto') },
                  { value: 'light', label: t('themeLight') },
                  { value: 'dark', label: t('themeDark') },
                ]}
              />
            </Row>
            <Row icon="captions" label={t('language')}>
              <Segmented<Language>
                label={t('language')}
                value={s.language}
                onChange={s.setLanguage}
                options={[
                  { value: 'auto', label: t('languageAuto') },
                  { value: 'en', label: 'English' },
                  { value: 'vi', label: 'Tiếng Việt' },
                ]}
              />
            </Row>
          </Group>
          <Group title={t('playback')}>
            <Toggle icon="next" label={t('autoplay')} name="autoplay" />
            <Row icon="settings" label={t('defaultQuality')} detail={t('defaultQualityAbout')}>
              <Pick
                value={s.quality}
                onChange={(quality) => s.update({ quality })}
                label={t('defaultQuality')}
                options={[0, 2160, 1440, 1080, 720, 480, 360].map((h) => ({ value: h, label: h === 0 ? t('auto') : `${h}p` }))}
              />
            </Row>
            <Row icon="speed" label={t('defaultSpeed')}>
              <Pick
                value={s.speed}
                onChange={(speed) => s.update({ speed })}
                label={t('defaultSpeed')}
                options={[0.75, 1, 1.25, 1.5, 1.75, 2].map((v) => ({ value: v, label: v === 1 ? t('normal') : `${v}×` }))}
              />
            </Row>
            <Row icon="forward" label={t('seekStepLabel')}>
              <Pick value={s.seekStep} onChange={(seekStep) => s.update({ seekStep })} label={t('seekStepLabel')} options={[5, 10, 15, 30].map((v) => ({ value: v, label: t('seconds', v) }))} />
            </Row>
            <Toggle icon="captions" label={t('captionsAlways')} name="captionsAlways" />
          </Group>
        </div>
        <div className="flex flex-col gap-7">
          <Group title={t('privacy')}>
            <Toggle icon="history" label={t('pauseHistory')} detail={t('pauseHistoryAbout')} name="incognito" />
            <Row icon="search" label={t('clearSearches')}>
              <Action disabled={s.searches.length === 0} onClick={() => s.update({ searches: [] })}>
                {t('clear')}
              </Action>
            </Row>
            <Row icon="trash" label={t('clearHistory')}>
              <Action danger disabled={historyCount === 0} onClick={() => window.confirm(t('clearHistoryAsk')) && clearHistory()}>
                {t('clear')}
              </Action>
            </Row>
          </Group>
          <AboutGroup />
          <Group>
            <Link to="/settings/capytube" className="press flex min-h-16 items-center gap-4 px-4 py-3 hover:bg-fill">
              <Logo size={34} />
              <span className="flex-1">
                <span className="block text-[15px] font-semibold">{t('capySettings')}</span>
                <span className="block text-[12.5px] text-muted">{t('capySettingsAbout')}</span>
              </span>
              <Icon name="chevronRight" size={18} className="text-muted" />
            </Link>
          </Group>
        </div>
      </Columns>
    </section>
  )
}

const CATEGORIES: { value: SegmentCategory; label: Key }[] = [
  { value: 'sponsor', label: 'catSponsor' },
  { value: 'selfpromo', label: 'catSelfpromo' },
  { value: 'interaction', label: 'catInteraction' },
  { value: 'intro', label: 'catIntro' },
  { value: 'outro', label: 'catOutro' },
  { value: 'preview', label: 'catPreview' },
  { value: 'music_offtopic', label: 'catMusic' },
  { value: 'filler', label: 'catFiller' },
]

/** What CapyTube adds on top of YouTube, as on the app's "CapyTube settings" page. */
export function CapySettingsPage() {
  const t = useT()
  const s = useSettings()
  return (
    <section className="mx-auto flex w-full max-w-[1280px] flex-col gap-7">
      <header className="flex items-center gap-3">
        <Link to="/settings" aria-label={t('settings')} className="press grid size-10 place-items-center rounded-full hover:bg-fill">
          <Icon name="back" />
        </Link>
        <Logo size={34} />
        <div>
          <h1 className="font-display text-[26px] font-bold leading-tight tracking-tight">{t('capySettings')}</h1>
          <p className="text-[13px] text-muted">{t('capySettingsAbout')}</p>
        </div>
      </header>
      <Columns>
        <div className="flex flex-col gap-7">
          <Group title={t('player')}>
            <Toggle icon="forward" label={t('sponsorBlock')} detail={t('sponsorBlockAbout')} name="sponsorBlock" />
            {s.sponsorBlock && (
              <div className="flex flex-wrap gap-2 px-4 pb-4 pt-1">
                {CATEGORIES.map((c) => {
                  const on = s.sponsorCategories.includes(c.value)
                  return (
                    <button
                      key={c.value}
                      aria-pressed={on}
                      onClick={() => s.update({ sponsorCategories: on ? s.sponsorCategories.filter((x) => x !== c.value) : [...s.sponsorCategories, c.value] })}
                      className={`press flex h-8 items-center gap-1.5 rounded-full px-3 text-[13px] font-medium first-letter:uppercase ${on ? 'bg-accent-soft text-on-accent-soft' : 'bg-fill text-muted hover:text-fg'}`}
                    >
                      {on && <Icon name="check" size={14} />}
                      <span className="first-letter:uppercase">{t(c.label)}</span>
                    </button>
                  )
                })}
              </div>
            )}
            <Toggle icon="dislike" label={t('showDislikes')} detail={t('dislikesAbout')} name="dislikes" />
            <Toggle icon="headphones" label={t('audioOnly')} detail={t('audioOnlyAbout')} name="audioOnly" />
            <Toggle icon="fullscreenExit" label={t('exitFullscreenAtEnd')} name="exitFullscreenAtEnd" />
          </Group>
        </div>
        <div className="flex flex-col gap-7">
          <Group title={t('whatYouSee')}>
            <Toggle icon="shorts" label={t('hideShorts')} name="hideShorts" />
            <Toggle icon="history" label={t('hideWatched')} name="hideWatched" />
            <Toggle icon="comment" label={t('hideComments')} name="hideComments" />
            <Toggle icon="playlist" label={t('hideRelated')} name="hideRelated" />
            <Toggle icon="moon" label={t('pureBlack')} detail={t('pureBlackAbout')} name="pureBlack" />
          </Group>
          <Blocked />
        </div>
      </Columns>
    </section>
  )
}

/** Channels and words that never show up in lists. */
function Blocked() {
  const t = useT()
  const { blockedChannels, blockedWords, update } = useSettings()
  const [word, setWord] = useState('')
  const add = () => {
    const w = word.trim()
    if (w && !blockedWords.includes(w)) update({ blockedWords: [...blockedWords, w] })
    setWord('')
  }
  const chip = 'flex h-8 items-center gap-1.5 rounded-full bg-fill pl-3 pr-1 text-[13px] font-medium'
  const remove = 'grid size-6 place-items-center rounded-full text-muted hover:bg-[var(--line)] hover:text-fg'
  return (
    <Group title={t('blocked')}>
      <div className="flex flex-col gap-3 px-4 py-4">
        <p className="text-[13px] text-muted">{t('blockedAbout')}</p>
        <form
          className="flex gap-2"
          onSubmit={(e) => {
            e.preventDefault()
            add()
          }}
        >
          <input
            value={word}
            onChange={(e) => setWord(e.target.value)}
            placeholder={t('blockWord')}
            className="h-9 flex-1 rounded-full border border-line bg-transparent px-4 text-[14px] outline-none focus:border-accent/50"
          />
          <button disabled={!word.trim()} className="press h-9 rounded-full bg-fg px-4 text-[13.5px] font-semibold text-[var(--bg)] disabled:opacity-40">
            {t('add')}
          </button>
        </form>
        {blockedWords.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {blockedWords.map((w) => (
              <span key={w} className={chip}>
                “{w}”
                <button aria-label={t('remove')} className={remove} onClick={() => update({ blockedWords: blockedWords.filter((x) => x !== w) })}>
                  <Icon name="close" size={13} />
                </button>
              </span>
            ))}
          </div>
        )}
        {blockedChannels.length > 0 && (
          <>
            <h3 className="mt-2 text-[12px] font-semibold uppercase tracking-wide text-muted">{t('channels')}</h3>
            <div className="flex flex-wrap gap-2">
              {blockedChannels.map((c) => (
                <span key={c.id} className={chip}>
                  <Icon name="block" size={14} className="text-muted" />
                  {c.name}
                  <button aria-label={t('remove')} className={remove} onClick={() => update({ blockedChannels: blockedChannels.filter((x) => x.id !== c.id) })}>
                    <Icon name="close" size={13} />
                  </button>
                </span>
              ))}
            </div>
          </>
        )}
      </div>
    </Group>
  )
}

type Switch = { [K in keyof Prefs]: Prefs[K] extends boolean ? K : never }[keyof Prefs]

function Toggle({ icon, label, detail, name }: { icon: IconName; label: string; detail?: string; name: Switch }) {
  const on = useSettings((s) => s[name])
  const update = useSettings((s) => s.update)
  return (
    <Row icon={icon} label={label} detail={detail} onClick={() => update({ [name]: !on })}>
      <span role="switch" aria-checked={on} aria-label={label} className={`relative h-[26px] w-[44px] shrink-0 rounded-full transition-colors duration-200 ${on ? 'bg-accent' : 'bg-[var(--line)]'}`}>
        <span className={`absolute top-[3px] size-5 rounded-full bg-white shadow-[0_1px_3px_rgb(0_0_0/0.25)] transition-[left] duration-200 ${on ? 'left-[21px]' : 'left-[3px]'}`} />
      </span>
    </Row>
  )
}

function Pick<T extends number>({ value, onChange, options, label }: { value: T; onChange(value: T): void; options: { value: T; label: string }[]; label: string }) {
  return (
    <select
      value={value}
      aria-label={label}
      onChange={(e) => onChange(Number(e.target.value) as T)}
      className="h-9 rounded-full border border-line bg-card px-3 text-[13.5px] font-medium outline-none focus:border-accent/50"
    >
      {options.map((o) => (
        <option key={o.value} value={o.value}>
          {o.label}
        </option>
      ))}
    </select>
  )
}

function Action({ children, onClick, disabled, danger }: { children: ReactNode; onClick(): void; disabled?: boolean; danger?: boolean }) {
  return (
    <button
      onClick={onClick}
      disabled={disabled}
      className={`press h-9 rounded-full px-4 text-[13.5px] font-semibold disabled:opacity-40 ${danger ? 'bg-red-500/10 text-red-600 hover:bg-red-500/20 dark:text-red-400' : 'bg-fill hover:bg-[var(--line)]'}`}
    >
      {children}
    </button>
  )
}

/** The version of CapyTube Desktop, and a way to look for a newer one now. */
function AboutGroup() {
  const t = useT()
  const [version, setVersion] = useState('')
  const { status, update, check, install } = useUpdater()
  useEffect(() => void updates?.version().then(setVersion), [])
  if (!updates) return null
  const line = status === 'checking' ? t('updateChecking') : status === 'latest' ? t('updateLatest') : status === 'failed' ? t('updateFailed')
    : update ? t('updateReady', update.version) : t('updateAbout')
  return (
    <Group title={t('about')}>
      <div className="flex min-h-16 items-center gap-4 px-4 py-3">
        <Logo size={34} />
        <span className="min-w-0 flex-1">
          <span className="block text-[15px] font-semibold">CapyTube {version}</span>
          <span className="block truncate text-[12.5px] text-muted">{line}</span>
        </span>
        {update && status === 'available'
          ? <button onClick={() => void install()} className="press h-9 rounded-full bg-accent px-4 text-[13.5px] font-semibold text-white">{t('updateNow')}</button>
          : <Action disabled={status === 'checking' || status === 'downloading'} onClick={() => void check()}>{t('checkUpdates')}</Action>}
      </div>
    </Group>
  )
}

/** The YouTube account, in CapyTube Desktop. */
function AccountGroup() {
  const t = useT()
  const { available, profile, signIn, signOut } = useAccount()
  if (!available) return null
  return (
    <Group title={t('account')}>
      <div className="flex min-h-16 items-center gap-4 px-4 py-3">
        {profile?.photo ? <img src={profile.photo} alt="" className="size-10 rounded-full bg-fill" /> : <span className="grid size-10 place-items-center rounded-full bg-fill text-muted"><Icon name="user" /></span>}
        <span className="min-w-0 flex-1">
          <span className="block truncate text-[15px] font-semibold">{profile ? profile.name : t('notSignedIn')}</span>
          <span className="block truncate text-[12.5px] text-muted">{profile ? profile.handle : t('signInAbout')}</span>
        </span>
        {profile ? <Action onClick={signOut}><span className="flex items-center gap-1.5"><Icon name="logout" size={16} />{t('signOut')}</span></Action>
          : <button onClick={signIn} className="press h-9 rounded-full bg-fg px-4 text-[13.5px] font-semibold text-[var(--bg)]">{t('signIn')}</button>}
      </div>
    </Group>
  )
}

/** Two even columns side by side, so a wide window has no empty half. */
function Columns({ children }: { children: ReactNode }) {
  return <div className="grid grid-cols-2 items-start gap-7">{children}</div>
}

function Group({ title, children }: { title?: string; children: ReactNode }) {
  return (
    <div>
      {title && <h2 className="mb-2 px-1 text-[12px] font-semibold uppercase tracking-wide text-muted">{title}</h2>}
      <div className="divide-y divide-[var(--line)] overflow-hidden rounded-2xl border border-line bg-card">{children}</div>
    </div>
  )
}

function Row({ icon, label, detail, children, onClick }: { icon?: IconName; label: string; detail?: string; children: ReactNode; onClick?(): void }) {
  const Tag = onClick ? 'button' : 'div'
  return (
    <Tag onClick={onClick} className={`flex min-h-14 w-full items-center justify-between gap-6 px-4 py-2.5 text-left ${onClick ? 'hover:bg-fill' : ''}`}>
      <span className="flex min-w-0 items-center gap-3.5">
        {icon && <Icon name={icon} size={20} className="shrink-0 text-muted" />}
        <span className="min-w-0">
          <span className="block text-[14px] font-medium">{label}</span>
          {detail && <span className="block text-[12.5px] text-muted">{detail}</span>}
        </span>
      </span>
      {children}
    </Tag>
  )
}
