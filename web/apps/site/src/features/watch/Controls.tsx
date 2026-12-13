import { useEffect, useState, type ReactNode } from 'react'
import { clock, type Chapter } from '@capytube/core'
import type { Segment } from '@capytube/youtube'
import type { Playback } from '@capytube/youtube/playback'
import { useT } from '../../i18n'
import { Icon, type IconName } from '../../ui/Icon'
import { SeekBar } from './SeekBar'
import type { MediaState } from './useMedia'
import { captions, control } from './video'
import { useSettings } from '../../settings/store'

const SPEEDS = [0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2]
const SLEEP_MINUTES = [15, 30, 45, 60, 90]

export interface ControlsProps {
  video: HTMLVideoElement | null
  playback: Playback | null
  media: MediaState
  chapters: Chapter[]
  segments: Segment[]
  fullscreen: boolean
  theatre: boolean
  visible: boolean
  onFullscreen(): void
  onTheatre(): void
  onMenu(open: boolean): void
  loop: boolean
  onLoop(): void
  sleep: number | 'end' | null
  onSleep(when: number | 'end' | null): void
  short?: boolean
  onNext?: () => void
}

type Page = 'main' | 'speed' | 'quality' | 'captions' | 'sleep'

/**
 * CapyTube's controls over the video, as few as YouTube's: play, next, volume and time on the
 * left; subtitles, one settings button, theatre and full screen on the right. Everything else
 * (speed, quality, subtitles, loop, sleep timer, sound only, picture in picture) lives in the
 * settings panel. J, L and the arrow keys still skip.
 */
export function Controls({ video, playback, media, chapters, segments, fullscreen, theatre, visible, onFullscreen, onTheatre, onMenu, loop, onLoop, sleep, onSleep, short, onNext }: ControlsProps) {
  const t = useT()
  const [page, setPage] = useState<Page | null>(null)
  const { audioOnly, setAudioOnly } = useSettings()
  useEffect(() => onMenu(page !== null), [page, onMenu])
  if (!video) return null

  const player = playback?.player
  const heights = [...new Set(player?.getVariantTracks().map((v) => v.height ?? 0).filter(Boolean) ?? [])].sort((a, b) => b - a)
  const active = player?.getVariantTracks().find((v) => v.active)?.height
  const automatic = player?.getConfiguration().abr.enabled ?? true
  const texts = player?.getTextTracks() ?? []
  const shownText = captions.shown(player)
  const done = () => setPage(null)
  const quality = active ? `${automatic ? `${t('auto')} · ` : ''}${active}p` : t('auto')
  const sleepLabel = sleep === null ? t('off') : sleep === 'end' ? t('endOfVideo') : t('on')

  return (
    <div className={`absolute inset-x-0 bottom-0 flex flex-col gap-1 bg-gradient-to-t from-black/70 via-black/25 to-transparent px-4 pb-3 pt-16 text-white transition-opacity duration-300 ${visible || page ? 'opacity-100' : 'pointer-events-none opacity-0'}`}
      onClick={(e) => e.stopPropagation()}>
      <SeekBar time={media.time} duration={media.duration} buffered={media.buffered} chapters={chapters} segments={segments} onSeek={(s) => control.seek(video, s)} />
      <div className="flex items-center gap-0.5">
        <Button icon={media.playing ? 'pause' : 'play'} label={t(media.playing ? 'pause' : 'play')} solid onClick={() => control.toggle(video)} />
        {onNext && <Button icon="next" label={t('nextVideo')} solid onClick={onNext} />}
        <div className="group/volume flex items-center">
          <Button icon={media.muted || media.volume === 0 ? 'volumeOff' : 'volume'} label={t(media.muted ? 'unmute' : 'mute')} onClick={() => control.mute(video)} />
          <input type="range" min={0} max={1} step={0.05} value={media.muted ? 0 : media.volume} aria-label={t('volume')}
            onChange={(e) => control.volume(video, Number(e.target.value))}
            className="w-0 accent-[var(--tangerine)] opacity-0 transition-all duration-300 group-hover/volume:mr-2 group-hover/volume:w-20 group-hover/volume:opacity-100 focus:w-20 focus:opacity-100" />
        </div>
        <span className="ml-1.5 text-[13px] font-medium tabular-nums text-white/90">{clock(media.time)} / {clock(media.duration)}</span>
        <div className="ml-auto flex items-center gap-0.5">
          {texts.length > 0 && !short && (
            <Button icon="captions" label={t('captions')} pressed={Boolean(shownText)}
              onClick={() => captions.show(player, shownText ? null : captions.preferred(player))} />
          )}
          <div className="relative">
            <button onClick={() => setPage(page ? null : 'main')} aria-label={t('settings')} title={t('settings')} aria-expanded={page !== null}
              className="press relative grid size-10 place-items-center rounded-full hover:bg-white/15">
              <Icon name="settings" size={22} className={`transition-transform duration-300 ${page ? 'rotate-45' : ''}`} />
              {active && active >= 720 && <span className="absolute -right-0.5 top-0.5 rounded bg-[var(--tangerine)] px-1 text-[9px] font-bold leading-[14px] text-black">{active >= 2160 ? '4K' : 'HD'}</span>}
            </button>
            {page && (
                <div role="menu" aria-label={t('settings')} key={page}
                  className="pop-in absolute bottom-12 right-0 z-10 max-h-[min(380px,70vh)] w-64 origin-bottom-right overflow-y-auto rounded-2xl border border-white/15 bg-black/60 p-1.5 shadow-2xl backdrop-blur-2xl">
                  {page === 'main' && (
                    <>
                      <Row icon="speed" label={t('speed')} value={media.rate === 1 ? t('normal') : `${media.rate}×`} onClick={() => setPage('speed')} />
                      {heights.length > 0 && <Row icon="sparkle" label={t('quality')} value={quality} onClick={() => setPage('quality')} />}
                      {texts.length > 0 && <Row icon="captions" label={t('captions')} value={shownText ? shownText.label || shownText.language : t('off')} onClick={() => setPage('captions')} />}
                      {!short && <Toggle icon="loop" label={t('loop')} on={loop} onClick={onLoop} />}
                      <Row icon="moon" label={t('sleepTimer')} value={sleepLabel} onClick={() => setPage('sleep')} />
                      <Toggle icon="headphones" label={t('audioOnly')} on={audioOnly} onClick={() => setAudioOnly(!audioOnly)} />
                      {!short && document.pictureInPictureEnabled && <Row icon="pip" label={t('pip')} onClick={() => { control.pictureInPicture(video); done() }} />}
                    </>
                  )}
                  {page === 'speed' && (
                    <Sub title={t('speed')} onBack={() => setPage('main')}>
                      {SPEEDS.map((speed) => <Choice key={speed} checked={media.rate === speed} onClick={() => { control.rate(video, speed); done() }}>{speed === 1 ? t('normal') : `${speed}×`}</Choice>)}
                    </Sub>
                  )}
                  {page === 'quality' && (
                    <Sub title={t('quality')} onBack={() => setPage('main')}>
                      <Choice checked={automatic} onClick={() => { player?.configure({ abr: { enabled: true } }); done() }}>{t('auto')}{automatic && active ? ` (${active}p)` : ''}</Choice>
                      {heights.map((height) => (
                        <Choice key={height} checked={!automatic && active === height} onClick={() => {
                          const track = player?.getVariantTracks().filter((v) => v.height === height).sort((a, b) => b.bandwidth - a.bandwidth)[0]
                          if (player && track) { player.configure({ abr: { enabled: false } }); player.selectVariantTrack(track, true) }
                          done()
                        }}>{height}p{height >= 2160 ? ' 4K' : height >= 1440 ? ' QHD' : height >= 720 ? ' HD' : ''}</Choice>
                      ))}
                    </Sub>
                  )}
                  {page === 'captions' && (
                    <Sub title={t('captions')} onBack={() => setPage('main')}>
                      <Choice checked={!shownText} onClick={() => { captions.show(player, null); done() }}>{t('off')}</Choice>
                      {texts.map((track) => <Choice key={track.id} checked={shownText?.id === track.id} onClick={() => { captions.show(player, track); done() }}>{track.label || track.language}</Choice>)}
                    </Sub>
                  )}
                  {page === 'sleep' && (
                    <Sub title={t('sleepTimer')} onBack={() => setPage('main')}>
                      <Choice checked={sleep === null} onClick={() => { onSleep(null); done() }}>{t('off')}</Choice>
                      {SLEEP_MINUTES.map((m) => <Choice key={m} checked={false} onClick={() => { onSleep(Date.now() + m * 60_000); done() }}>{t('minutes', m)}</Choice>)}
                      <Choice checked={sleep === 'end'} onClick={() => { onSleep('end'); done() }}>{t('endOfVideo')}</Choice>
                    </Sub>
                  )}
                </div>
              )}
          </div>
          {!fullscreen && !short && <Button icon="theatre" label={t('theatre')} pressed={theatre} onClick={onTheatre} />}
          <Button icon={fullscreen ? 'fullscreenExit' : 'fullscreen'} label={t(fullscreen ? 'exitFullscreen' : 'fullscreen')} onClick={onFullscreen} />
        </div>
      </div>
    </div>
  )
}

function Button({ icon, label, onClick, solid, pressed }: { icon: IconName; label: string; onClick(): void; solid?: boolean; pressed?: boolean }) {
  return (
    <button onClick={onClick} aria-label={label} title={label} aria-pressed={pressed}
      className={`press relative grid size-10 place-items-center rounded-full transition-colors hover:bg-white/15 ${pressed ? 'text-[var(--tangerine)]' : ''}`}>
      <Icon name={icon} size={22} solid={solid} />
      {pressed && icon === 'captions' && <span className="absolute bottom-1.5 h-0.5 w-4 rounded-full bg-[var(--tangerine)]" />}
    </button>
  )
}

const rowClass = 'flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-[14px] hover:bg-white/12'

function Row({ icon, label, value, onClick }: { icon: IconName; label: string; value?: string; onClick(): void }) {
  return (
    <button role="menuitem" onClick={onClick} className={rowClass}>
      <Icon name={icon} size={19} className="shrink-0 text-white/80" />
      <span className="flex-1">{label}</span>
      {value && <span className="truncate text-[13px] text-white/60">{value}</span>}
      {value !== undefined && <Icon name="chevronRight" size={15} className="shrink-0 text-white/50" />}
    </button>
  )
}

function Toggle({ icon, label, on, onClick }: { icon: IconName; label: string; on: boolean; onClick(): void }) {
  return (
    <button role="menuitemcheckbox" aria-checked={on} onClick={onClick} className={rowClass}>
      <Icon name={icon} size={19} className="shrink-0 text-white/80" />
      <span className="flex-1">{label}</span>
      <span className={`relative h-5 w-9 shrink-0 rounded-full transition-colors ${on ? 'bg-[var(--tangerine)]' : 'bg-white/25'}`}>
        <span className={`absolute top-0.5 size-4 rounded-full bg-white transition-[left] duration-200 ${on ? 'left-[18px]' : 'left-0.5'}`} />
      </span>
    </button>
  )
}

function Sub({ title, onBack, children }: { title: string; onBack(): void; children: ReactNode }) {
  return (
    <>
      <button onClick={onBack} className="mb-1 flex w-full items-center gap-2 border-b border-white/10 px-2 pb-2 pt-1.5 text-[13.5px] font-semibold hover:text-[var(--tangerine)]">
        <Icon name="back" size={17} />{title}
      </button>
      {children}
    </>
  )
}

function Choice({ checked, onClick, children }: { checked: boolean; onClick(): void; children: ReactNode }) {
  return (
    <button role="menuitemradio" aria-checked={checked} onClick={onClick} className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-left text-[14px] hover:bg-white/12">
      <span className="w-4">{checked && <Icon name="check" size={16} />}</span>
      {children}
    </button>
  )
}
