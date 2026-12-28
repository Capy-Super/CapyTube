import { useEffect, useState, type ReactNode } from 'react'
import { clock, type Chapter, type Storyboard } from '@capytube/core'
import type { Segment } from '@capytube/youtube'
import type { Playback } from '@capytube/youtube/playback'
import { useT } from '../../i18n'
import { Icon, type IconName } from '../../ui/Icon'
import { SeekBar } from './SeekBar'
import { useClock, type MediaState } from './useMedia'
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
  storyboard?: Storyboard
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
export function Controls({ video, playback, media, chapters, segments, storyboard, fullscreen, theatre, visible, onFullscreen, onTheatre, onMenu, loop, onLoop, sleep, onSleep, short, onNext }: ControlsProps) {
  const t = useT()
  const [page, setPage] = useState<Page | null>(null)
  const audioOnly = useSettings((s) => s.audioOnly)
  const setAudioOnly = useSettings((s) => s.setAudioOnly)
  const fill = useSettings((s) => s.fill)
  const update = useSettings((s) => s.update)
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
    // The settings panel is beside the bar, not in it: glass inside glass would not blur the picture.
    <div className="contents" onClick={(e) => e.stopPropagation()} onKeyDown={(e) => e.key === 'Escape' && done()}>
      {/* A press anywhere else closes the panel, and does only that. */}
      {page && <div className="fixed inset-0" onClick={done} />}
      {page && (
        <div role="menu" aria-label={t('settings')} key={page}
          className="glass-video pop-in absolute bottom-[100px] pointer-coarse:bottom-[122px] right-3 z-10 w-64 origin-bottom-right rounded-2xl">
          <div className="quiet-scroll max-h-[min(360px,60vh)] overflow-y-auto p-1.5 [scrollbar-gutter:auto]">
          {page === 'main' && (
            <>
              <Row icon="speed" label={t('speed')} value={media.rate === 1 ? t('normal') : `${media.rate}×`} onClick={() => setPage('speed')} />
              {heights.length > 0 && <Row icon="sparkle" label={t('quality')} value={quality} onClick={() => setPage('quality')} />}
              {texts.length > 0 && <Row icon="captions" label={t('captions')} value={shownText ? shownText.label || shownText.language : t('off')} onClick={() => setPage('captions')} />}
              {!short && !audioOnly && <Toggle icon="maximize" label={t('fill')} on={fill} onClick={() => update({ fill: !fill })} />}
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
        </div>
      )}
      <div className={`glass-video absolute inset-x-3 bottom-3 flex flex-col rounded-3xl px-3 pb-1.5 pt-1 transition-[opacity,visibility,translate] duration-250 ${visible || page ? '' : 'invisible translate-y-1 opacity-0'}`}>
      <SeekBar video={video} duration={media.duration} chapters={chapters} segments={segments} storyboard={storyboard} onSeek={(s) => control.seek(video, s)} />
      <div className="flex items-center gap-0.5">
        <Button icon={media.playing ? 'pause' : 'play'} label={t(media.playing ? 'pause' : 'play')} solid onClick={() => control.toggle(video)} />
        {onNext && <Button icon="next" label={t('nextVideo')} solid onClick={onNext} />}
        <div className="group/volume flex items-center">
          <Button icon={media.muted || media.volume === 0 ? 'volumeOff' : 'volume'} label={t(media.muted ? 'unmute' : 'mute')} onClick={() => control.mute(video)} />
          <input type="range" min={0} max={1} step={0.05} value={media.muted ? 0 : media.volume} aria-label={t('volume')}
            onChange={(e) => control.volume(video, Number(e.target.value))}
            className="w-0 accent-white opacity-0 transition-all duration-300 group-hover/volume:mr-2 group-hover/volume:w-20 group-hover/volume:opacity-100 focus:w-20 focus:opacity-100" />
        </div>
        <span className="ml-1.5 text-[12.5px] font-medium tabular-nums text-white/90"><Time video={video} /> / {clock(media.duration)}</span>
        <div className="ml-auto flex items-center gap-0.5">
          {texts.length > 0 && !short && (
            <Button icon="captions" label={t('captions')} pressed={Boolean(shownText)}
              onClick={() => captions.show(player, shownText ? null : captions.preferred(player))} />
          )}
          <div className="relative">
            <button onClick={() => setPage(page ? null : 'main')} aria-label={t('settings')} title={t('settings')} aria-expanded={page !== null}
              className="press relative grid size-9 pointer-coarse:size-11 place-items-center rounded-lg hover:bg-white/15">
              <Icon name="settings" size={20} className={`transition-transform duration-300 ${page ? 'rotate-45' : ''}`} />
              {active && active >= 720 && <span className="absolute -right-0.5 top-0.5 rounded-[3px] bg-white/90 px-[3px] text-[8.5px] font-bold leading-[12px] text-black">{active >= 2160 ? '4K' : 'HD'}</span>}
            </button>
          </div>
          {/* A narrow window has no list beside the player to put away. */}
          {!fullscreen && !short && <span className="max-desk:hidden"><Button icon="theatre" label={t('theatre')} pressed={theatre} onClick={onTheatre} /></span>}
          <Button icon={fullscreen ? 'fullscreenExit' : 'fullscreen'} label={t(fullscreen ? 'exitFullscreen' : 'fullscreen')} onClick={onFullscreen} />
        </div>
      </div>
      </div>
    </div>
  )
}

function Time({ video }: { video: HTMLVideoElement }) {
  return clock(useClock(video).time)
}

function Button({ icon, label, onClick, solid, pressed }: { icon: IconName; label: string; onClick(): void; solid?: boolean; pressed?: boolean }) {
  return (
    <button onClick={onClick} aria-label={label} title={label} aria-pressed={pressed}
      className={`press relative grid size-9 pointer-coarse:size-11 place-items-center rounded-lg transition-colors hover:bg-white/15 ${pressed ? 'text-[var(--tangerine)]' : ''}`}>
      <Icon name={icon} size={20} solid={solid} />
      {pressed && icon === 'captions' && <span className="absolute bottom-1.5 h-0.5 w-4 rounded-full bg-[var(--tangerine)]" />}
    </button>
  )
}

const rowClass = 'menu-row'

function Row({ icon, label, value, onClick }: { icon: IconName; label: string; value?: string; onClick(): void }) {
  return (
    <button role="menuitem" onClick={onClick} className={rowClass}>
      <Icon name={icon} size={17} className="shrink-0 text-white/80" />
      <span className="flex-1">{label}</span>
      {value && <span className="truncate text-[13px] text-white/60">{value}</span>}
      {value !== undefined && <Icon name="chevronRight" size={15} className="shrink-0 text-white/50" />}
    </button>
  )
}

function Toggle({ icon, label, on, onClick }: { icon: IconName; label: string; on: boolean; onClick(): void }) {
  return (
    <button role="menuitemcheckbox" aria-checked={on} onClick={onClick} className={rowClass}>
      <Icon name={icon} size={17} className="shrink-0 text-white/80" />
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
    <button role="menuitemradio" aria-checked={checked} onClick={onClick} className="menu-row">
      <span className="w-4">{checked && <Icon name="check" size={16} />}</span>
      {children}
    </button>
  )
}
