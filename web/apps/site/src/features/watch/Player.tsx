import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import { clock, type Chapter, type Storyboard, type Video } from '@capytube/core'
import type { Playback } from '@capytube/youtube/playback'
import { segments as sponsorSegments, type Segment, type SegmentCategory } from '@capytube/youtube'
import { useT, type Key } from '../../i18n'
import { Icon } from '../../ui/Icon'
import { Controls } from './Controls'
import { useMedia } from './useMedia'
import { useMediaSession } from './useMediaSession'
import { usePlayback } from './usePlayback'
import { useAccount } from '../../shared/youtube'
import { captions, control } from './video'
import { useSettings } from '../../settings/store'
import { usePositions } from '../../library/positions'

const NONE: Segment[] = []
const CATEGORY: Record<SegmentCategory, Key> = {
  sponsor: 'catSponsor', selfpromo: 'catSelfpromo', interaction: 'catInteraction', intro: 'catIntro',
  outro: 'catOutro', preview: 'catPreview', music_offtopic: 'catMusic', filler: 'catFiller',
}

/**
 * The video with CapyTube's controls: SABR playback, sponsor segments skipped, YouTube's keyboard
 * shortcuts, controls that step aside while the video plays. Under a finger, as on a phone: a tap
 * shows or hides the controls, two on the left or right skip.
 */
export function Player({ videoId, about, start, resumed = false, storyboard, chapters, theatre, onTheatre, next, onNext, short = false, shape = 16 / 9, onShape }: {
  videoId: string
  /** Its title and channel, once known, for Windows' media panel. */
  about?: Video
  start?: number
  /** [start] is where it was left last time; the viewer is told. */
  resumed?: boolean
  storyboard?: Storyboard
  chapters: Chapter[]
  theatre: boolean
  onTheatre(): void
  /** Played when this one ends (autoplay, or the next in the list), after a short count. */
  next?: Video
  onNext?(): void
  /** A Short: tall, and it plays round and round. */
  short?: boolean
  /** The box's width over its height, and what the picture would like it to be: no black bars around it. */
  shape?: number
  onShape?(shape: number): void
}) {
  const t = useT()
  const box = useRef<HTMLDivElement>(null)
  const element = useRef<HTMLVideoElement>(null)
  // The element as state too, for the controls: refs are not read while rendering.
  const [video, setVideo] = useState<HTMLVideoElement | null>(null)
  const { playback, failure, loading, retry } = usePlayback(element, videoId, start)
  const { available, profile, signIn } = useAccount()
  const audioOnly = useSettings((s) => s.audioOnly)
  const fill = useSettings((s) => s.fill)
  const sponsorBlock = useSettings((s) => s.sponsorBlock)
  const sponsorCategories = useSettings((s) => s.sponsorCategories)
  const exitFullscreenAtEnd = useSettings((s) => s.exitFullscreenAtEnd)
  const seekStep = useSettings((s) => s.seekStep)
  const seen = useMedia(element)
  const media = { ...seen, waiting: seen.waiting || loading }
  const [loop, setLoop] = useState(false)
  /** When to pause: a time (ms since 1970), "end" of this video, or never. */
  const [sleep, setSleep] = useState<number | 'end' | null>(null)
  const [fullscreen, setFullscreen] = useState(false)
  const [active, setActive] = useState(true)
  const [menuOpen, setMenuOpen] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const idle = useRef<ReturnType<typeof setTimeout>>(undefined)

  const { data: segments = NONE } = useQuery({
    queryKey: ['sponsor', videoId, sponsorCategories],
    queryFn: () => sponsorSegments(videoId, sponsorCategories),
    enabled: sponsorBlock && sponsorCategories.length > 0,
    staleTime: Infinity,
    retry: false,
  })

  // The viewer's defaults, once each new video's player is ready: speed, sharpest picture, subtitles.
  useEffect(() => {
    const video = element.current
    const player = playback?.player
    if (!video || !player) return
    const { speed, quality, captionsAlways } = useSettings.getState()
    video.playbackRate = speed
    if (quality > 0) {
      const fit = player.getVariantTracks().filter((v) => (v.height ?? 0) <= quality).sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || b.bandwidth - a.bandwidth)[0]
      if (fit) { player.configure({ abr: { enabled: false } }); player.selectVariantTrack(fit, true) }
    }
    if (captionsAlways) captions.show(player, captions.preferred(player))
  }, [playback])

  useMediaSession(video, about, seekStep, onNext)

  // The volume is the viewer's, not the video's: it stays from one to the next and after closing the app.
  useEffect(() => {
    const video = element.current
    if (!video) return
    const [level, muted] = JSON.parse(localStorage.getItem('capytube-volume') ?? '[1,false]') as [number, boolean]
    video.volume = level
    video.muted = muted
    const save = () => localStorage.setItem('capytube-volume', JSON.stringify([video.volume, video.muted]))
    video.addEventListener('volumechange', save)
    return () => video.removeEventListener('volumechange', save)
  }, [])

  // The picture's own shape. Tall ones keep some bars: the page below must stay in sight.
  useEffect(() => {
    if (!video || !onShape) return
    const read = () => { if (video.videoWidth) onShape(Math.min(2.4, Math.max(4 / 3, Math.round((video.videoWidth / video.videoHeight) * 100) / 100))) }
    video.addEventListener('resize', read)
    return () => video.removeEventListener('resize', read)
  }, [video, onShape])

  // Where it was left, every few seconds and on leaving; not for Shorts, live streams or a paused history.
  useEffect(() => {
    if (!video || !playback || short) return
    let last = 0
    const save = () => {
      if (Math.abs(video.currentTime - last) < 5 || !Number.isFinite(video.duration) || playback.player.isLive() || useSettings.getState().incognito) return
      last = video.currentTime
      usePositions.getState().save(videoId, last, video.duration)
    }
    const events = ['timeupdate', 'pause', 'ended'] as const
    events.forEach((name) => video.addEventListener(name, save))
    return () => events.forEach((name) => video.removeEventListener(name, save))
  }, [video, playback, videoId, short])

  // A timestamp pressed in the description or a comment.
  useEffect(() => {
    const seek = (e: Event) => {
      const video = element.current
      if (!video) return
      control.seek(video, (e as CustomEvent<number>).detail)
      void video.play()
      box.current?.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
    }
    window.addEventListener('capytube-seek', seek)
    return () => window.removeEventListener('capytube-seek', seek)
  }, [])

  useEffect(() => { if (element.current) element.current.loop = loop || short }, [loop, short, playback])

  // The sleep timer: pause when its time comes.
  useEffect(() => {
    if (typeof sleep !== 'number') return
    const timer = setTimeout(() => { element.current?.pause(); setSleep(null) }, Math.max(0, sleep - Date.now()))
    return () => clearTimeout(timer)
  }, [sleep])

  // At the end: leave full screen if asked. A sleep timer set to "end" keeps the next video from starting.
  const ended = media.ended
  useEffect(() => {
    if (ended && exitFullscreenAtEnd && document.fullscreenElement) void document.exitFullscreen()
  }, [ended, exitFullscreenAtEnd])
  const counting = ended && !loop && !short && sleep !== 'end' && Boolean(next && onNext)

  // Step over sponsor segments as playback reaches them, and say so.
  const skipped = useRef(new Set<number>())
  useEffect(() => skipped.current.clear(), [videoId])
  useEffect(() => {
    const video = element.current
    if (!video || segments.length === 0) return
    const look = () => {
      const now = video.currentTime
      const segment = video.paused ? undefined : segments.find((s) => now >= s.start && now < s.end - 0.5 && !skipped.current.has(s.start))
      if (!segment) return
      skipped.current.add(segment.start)
      control.seek(video, segment.end)
      setNotice(t('skipped', t(CATEGORY[segment.category])))
    }
    video.addEventListener('timeupdate', look)
    return () => video.removeEventListener('timeupdate', look)
  }, [segments, t])
  const [told, setTold] = useState<Playback | null>(null)
  if (playback && playback !== told) {
    setTold(playback)
    if (resumed && start && !told) setNotice(t('resumed', clock(start)))
  }
  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), 3000)
    return () => clearTimeout(timer)
  }, [notice])

  const wake = useCallback(() => {
    setActive(true)
    clearTimeout(idle.current)
    idle.current = setTimeout(() => setActive(false), 2500)
  }, [])
  // Counts from the start of playing too: the pointer may never move over a video just opened.
  useEffect(() => {
    if (media.playing) idle.current = setTimeout(() => setActive(false), 2500)
    return () => clearTimeout(idle.current)
  }, [media.playing])
  const leave = () => {
    clearTimeout(idle.current)
    setActive(false)
  }

  /** The last press was a finger's, and what it found: a tap must not hide the controls it has just shown. */
  const finger = useRef(false)
  const found = useRef(false)

  const toggleFullscreen = useCallback(() => {
    if (document.fullscreenElement) void document.exitFullscreen()
    else void box.current?.requestFullscreen()
  }, [])
  // Going in or out of full screen, the picture settles with a short zoom (see .fs-in / .fs-out).
  const [settle, setSettle] = useState<'fs-in' | 'fs-out' | ''>('')
  useEffect(() => {
    const change = () => {
      const on = document.fullscreenElement === box.current
      setFullscreen(on)
      setSettle(on ? 'fs-in' : 'fs-out')
    }
    document.addEventListener('fullscreenchange', change)
    return () => document.removeEventListener('fullscreenchange', change)
  }, [])

  // YouTube's keys, while no text field has the focus.
  useEffect(() => {
    const keys = (e: KeyboardEvent) => {
      const video = element.current
      const target = e.target as HTMLElement
      if (!video || e.ctrlKey || e.metaKey || e.altKey || target.closest('input, textarea, [contenteditable]')) return
      const by = (s: number) => control.seekBy(video, s)
      switch (e.key) {
        case ' ': case 'k': case 'K': if (target.closest('button')) return; control.toggle(video); break
        case 'j': case 'J': by(-seekStep); break
        case 'l': case 'L': by(seekStep); break
        case 'ArrowLeft': if (target.closest('[role=slider]')) return; by(-5); break
        case 'ArrowRight': if (target.closest('[role=slider]')) return; by(5); break
        case 'ArrowUp': case 'ArrowDown': {
          if (short) return
          control.volume(video, Math.min(1, Math.max(0, Math.round((video.muted ? 0 : video.volume) * 20 + (e.key === 'ArrowUp' ? 1 : -1)) / 20)))
          setNotice(t('volumeIs', Math.round(video.volume * 100)))
          break
        }
        case 'f': case 'F': toggleFullscreen(); break
        case 'm': case 'M': control.mute(video); break
        case 't': case 'T': onTheatre(); break
        case '>': control.rate(video, video.playbackRate + 0.25); break
        case '<': control.rate(video, video.playbackRate - 0.25); break
        case 'c': case 'C': {
          const player = playback?.player
          captions.show(player, captions.shown(player) ? null : captions.preferred(player))
          break
        }
        case 'Tab': wake(); return
        default:
          if (/^[0-9]$/.test(e.key) && video.duration) control.seek(video, (Number(e.key) / 10) * video.duration)
          else return
      }
      e.preventDefault()
      wake()
    }
    window.addEventListener('keydown', keys)
    return () => window.removeEventListener('keydown', keys)
  }, [playback, toggleFullscreen, onTheatre, wake, seekStep, short, t])

  const showControls = active || !media.playing || menuOpen
  const tap = () => {
    if (!video) return
    if (!finger.current) control.toggle(video)
    else if (found.current) leave()
  }
  const doubleTap = (e: React.MouseEvent) => {
    const { left, width } = e.currentTarget.getBoundingClientRect()
    const at = (e.clientX - left) / width
    if (!video || !finger.current || (at > 0.35 && at < 0.65)) return toggleFullscreen()
    control.seekBy(video, at < 0.5 ? -seekStep : seekStep)
    setNotice(`${at < 0.5 ? '−' : '+'}${seekStep} s`)
  }
  return (
    <div ref={box} onPointerMove={wake} onPointerDown={(e) => { finger.current = e.pointerType === 'touch'; found.current = showControls; wake() }}
      // A finger leaves as soon as it lifts; the controls it asked for stay.
      onPointerLeave={(e) => e.pointerType === 'mouse' && leave()} onAnimationEnd={(e) => e.target === e.currentTarget && setSettle('')} style={fullscreen || short ? undefined : { aspectRatio: shape }}
      className={`${settle} group/player relative w-full touch-manipulation overflow-hidden bg-black ${fullscreen ? 'h-dvh' : short ? 'aspect-[9/16] rounded-3xl' : 'rounded-3xl'} transition-[border-radius] duration-300 ${showControls ? '' : 'cursor-none'}`}>
      <video ref={(el) => { element.current = el; setVideo(el) }} playsInline className={`capy-video size-full ${fill && !short ? 'object-cover' : ''}`} onClick={tap} onDoubleClick={doubleTap} />
      {/* The picture of the video until it moves, instead of black. */}
      {loading && !failure && !audioOnly && <img src={`https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`} alt="" className="pointer-events-none absolute inset-0 size-full object-cover" />}
      {audioOnly && !failure && <AudioOnly videoId={videoId} playing={media.playing} label={t('audioOnly')} />}
      {media.waiting && !failure && (
        <div className="pointer-events-none absolute inset-0 grid place-items-center">
          <div className="size-12 animate-spin rounded-full border-[3px] border-white/20 border-t-white/90" />
        </div>
      )}
      <Captions video={video} lifted={showControls} />
      {counting && next && onNext && <UpNext video={next} onPlay={onNext} label={t('upNext')} cancel={t('cancel')} />}
      {/* While it plays, only for fingers: the bar's own is small for them. */}
      {showControls && !menuOpen && !media.waiting && !failure && !counting && (
        <button onClick={() => video && control.toggle(video)} aria-label={t(media.playing ? 'pause' : 'play')}
          className={`${media.playing ? 'hidden pointer-coarse:grid' : 'grid'} glass-video press absolute left-1/2 top-1/2 size-16 -translate-x-1/2 -translate-y-1/2 place-items-center rounded-3xl`}>
          <Icon name={media.playing ? 'pause' : 'play'} solid size={32} />
        </button>
      )}
      {failure && (
        <div role="alert" className="absolute inset-0 grid place-content-center justify-items-center gap-4 p-6 text-center text-[15px] text-white/85">
          <p>{failure.reason ? t('playErrorReason', failure.reason) : t(failure.lost ? 'playLost' : 'playError')}</p>
          <div className="flex gap-2">
            {failure.signIn && available && !profile && <button onClick={signIn} className="btn btn-main">{t('signIn')}</button>}
            <button data-retry onClick={retry} className="btn bg-white text-black hover:bg-white/85">{t('retry')}</button>
          </div>
        </div>
      )}
      {notice && <p role="status" className="glass-video pop-in absolute left-3 top-3 rounded-lg px-3 py-1.5 text-[13px] font-semibold">{notice}</p>}
      <Controls video={video} playback={playback} media={media} chapters={chapters} segments={segments} storyboard={storyboard}
        fullscreen={fullscreen} theatre={theatre} visible={showControls} onFullscreen={toggleFullscreen} onTheatre={onTheatre} onMenu={setMenuOpen}
        loop={loop} onLoop={() => setLoop(!loop)} sleep={sleep} onSleep={setSleep} short={short} onNext={next && onNext} />
    </div>
  )
}

/**
 * Subtitles drawn by CapyTube above everything on the video (the sound-only record too), and
 * lifted over the controls while they show. The browser's own drawing sits inside the video,
 * under every layer, so it is hidden (.capy-video::cue).
 */
function Captions({ video, lifted }: { video: HTMLVideoElement | null; lifted: boolean }) {
  const [text, setText] = useState('')
  useEffect(() => {
    if (!video) return
    const read = () => {
      const track = [...video.textTracks].find((t) => t.mode === 'showing')
      const cues = track?.activeCues ? [...track.activeCues] as VTTCue[] : []
      setText(cues.map((cue) => cue.text.replace(/<[^>]+>/g, '')).join('\n'))
    }
    const events = ['timeupdate', 'seeked'] as const
    events.forEach((name) => video.addEventListener(name, read))
    video.textTracks.addEventListener('change', read)
    return () => {
      events.forEach((name) => video.removeEventListener(name, read))
      video.textTracks.removeEventListener('change', read)
    }
  }, [video])
  if (!text) return null
  return (
    <div className={`pointer-events-none absolute inset-x-0 flex justify-center px-[8%] transition-[bottom] duration-300 ${lifted ? 'bottom-28 pointer-coarse:bottom-34' : 'bottom-[6%]'}`}>
      <p className="whitespace-pre-line rounded-lg bg-black/70 px-3 py-1 text-center text-[clamp(15px,2vw,30px)] font-semibold leading-snug text-white">{text}</p>
    </div>
  )
}

/** When a video ends: what comes next, played after five seconds unless cancelled. */
function UpNext({ video, onPlay, label, cancel }: { video: Video; onPlay(): void; label: string; cancel: string }) {
  const [left, setLeft] = useState(5)
  const [stopped, setStopped] = useState(false)
  useEffect(() => {
    if (stopped) return
    const timer = setTimeout(() => {
      if (left > 1) return setLeft(left - 1)
      // Once: the video after it is "next" as soon as this one opens.
      setStopped(true)
      onPlay()
    }, 1000)
    return () => clearTimeout(timer)
  }, [left, stopped, onPlay])
  if (stopped) return null
  return (
    <div className="absolute inset-0 grid place-items-center bg-black/45">
      <div className="glass-video pop-in flex w-[400px] flex-col gap-3 rounded-3xl p-4">
        <p className="text-[13px] font-semibold text-white/70">{label} · {left}</p>
        <button onClick={onPlay} className="press flex gap-3 rounded-2xl text-left">
          <span className="relative w-40 shrink-0 overflow-hidden rounded-xl">
            <img src={video.thumbnail} alt="" className="aspect-video w-full object-cover" />
            <span className="absolute inset-0 grid place-items-center bg-black/30"><Icon name="play" solid size={30} /></span>
          </span>
          <span className="min-w-0">
            <span className="line-clamp-3 text-[15px] font-semibold leading-snug">{video.title}</span>
            <span className="mt-1 block truncate text-[13px] text-white/70">{video.channel.name}</span>
          </span>
        </button>
        <div className="flex gap-2">
          <button onClick={() => setStopped(true)} className="btn flex-1 bg-white/15 hover:bg-white/25">{cancel}</button>
          <button onClick={onPlay} className="btn flex-1 bg-white text-black hover:bg-white/85">{label}</button>
        </div>
      </div>
    </div>
  )
}

/** In sound-only mode: a record that turns while it plays, the video's picture as its label, and a ring of sound around it. */
function AudioOnly({ videoId, playing, label }: { videoId: string; playing: boolean; label: string }) {
  const art = `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`
  return (
    <div className={`pointer-events-none absolute inset-0 grid place-items-center overflow-hidden bg-black ${playing ? 'eq-on' : ''}`}>
      <img src={art} alt="" className="absolute inset-0 size-full scale-125 object-cover opacity-45 blur-3xl" />
      <div className="relative aspect-square h-[72%]">
        {/* The ring: bars standing on the record's edge, each with its own beat. */}
        {Array.from({ length: BARS }, (_, i) => (
          <div key={i} className="absolute inset-0" style={{ transform: `rotate(${(i * 360) / BARS}deg)` }}>
            <span className="wave absolute bottom-[88%] left-1/2 h-[10%] w-[2.5px] -translate-x-1/2 rounded-full"
              style={{ animationDuration: `${0.55 + ((i * 37) % 11) / 18}s`, animationDelay: `${-((i * 53) % 17) / 13}s` }} />
          </div>
        ))}
        <div className="absolute inset-[12%] rounded-full shadow-[0_20px_60px_rgb(0_0_0/0.6)]">
          <div className="vinyl spin absolute inset-0 rounded-full">
            <img src={art} alt="" className="absolute inset-[31%] size-[38%] rounded-full object-cover ring-2 ring-black/60" />
            <span className="absolute left-1/2 top-1/2 size-[4%] -translate-1/2 rounded-full bg-black ring-1 ring-white/20" />
          </div>
          {/* The light stays where it is while the grooves turn under it. */}
          <div className="vinyl-sheen absolute inset-0 rounded-full" />
        </div>
      </div>
      <div className="glass-video absolute top-[6%] flex items-center gap-2 rounded-lg px-3 py-1.5 text-[13px] font-semibold">
        <Icon name="headphones" size={16} className="text-[var(--tangerine)]" />{label}
      </div>
    </div>
  )
}

const BARS = 72
