import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import type { Chapter, Video } from '@capytube/core'
import { segments as sponsorSegments, type Segment, type SegmentCategory } from '@capytube/youtube'
import { useT, type Key } from '../../i18n'
import { Icon } from '../../ui/Icon'
import { Controls } from './Controls'
import { useMedia } from './useMedia'
import { usePlayback } from './usePlayback'
import { captions, control } from './video'
import { useSettings } from '../../settings/store'

const CATEGORY: Record<SegmentCategory, Key> = {
  sponsor: 'catSponsor', selfpromo: 'catSelfpromo', interaction: 'catInteraction', intro: 'catIntro',
  outro: 'catOutro', preview: 'catPreview', music_offtopic: 'catMusic', filler: 'catFiller',
}

/**
 * The video with CapyTube's controls: SABR playback, sponsor segments skipped, YouTube's keyboard
 * shortcuts, controls that step aside while the video plays.
 */
export function Player({ videoId, start, chapters, theatre, onTheatre, next, onNext, short = false }: {
  videoId: string
  start?: number
  chapters: Chapter[]
  theatre: boolean
  onTheatre(): void
  /** Played when this one ends (autoplay, or the next in the list), after a short count. */
  next?: Video
  onNext?(): void
  /** A Short: tall, and it plays round and round. */
  short?: boolean
}) {
  const t = useT()
  const box = useRef<HTMLDivElement>(null)
  const element = useRef<HTMLVideoElement>(null)
  // The element as state too, for the controls: refs are not read while rendering.
  const [video, setVideo] = useState<HTMLVideoElement | null>(null)
  const { playback, failure } = usePlayback(element, videoId, start)
  const audioOnly = useSettings((s) => s.audioOnly)
  const { sponsorBlock, sponsorCategories, speed, quality, captionsAlways, exitFullscreenAtEnd, seekStep } = useSettings()
  const media = useMedia(element)
  const [loop, setLoop] = useState(false)
  /** When to pause: a time (ms since 1970), "end" of this video, or never. */
  const [sleep, setSleep] = useState<number | 'end' | null>(null)
  const [fullscreen, setFullscreen] = useState(false)
  const [active, setActive] = useState(true)
  const [menuOpen, setMenuOpen] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const idle = useRef<ReturnType<typeof setTimeout>>(undefined)

  const { data: segments = [] } = useQuery({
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
    video.playbackRate = speed
    if (quality > 0) {
      const fit = player.getVariantTracks().filter((v) => (v.height ?? 0) <= quality).sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || b.bandwidth - a.bandwidth)[0]
      if (fit) { player.configure({ abr: { enabled: false } }); player.selectVariantTrack(fit, true) }
    }
    if (captionsAlways) captions.show(player, captions.preferred(player))
  }, [playback]) // eslint-disable-line react-hooks/exhaustive-deps -- only when a new video starts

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
    if (!video || !media.playing) return
    const segment = segments.find((s: Segment) => media.time >= s.start && media.time < s.end - 0.5 && !skipped.current.has(s.start))
    if (!segment) return
    skipped.current.add(segment.start)
    control.seek(video, segment.end)
    setNotice(t('skipped', t(CATEGORY[segment.category])))
  }, [media.time, media.playing, segments, t])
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
  useEffect(() => () => clearTimeout(idle.current), [])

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
        default:
          if (/^[0-9]$/.test(e.key) && video.duration) control.seek(video, (Number(e.key) / 10) * video.duration)
          else return
      }
      e.preventDefault()
      wake()
    }
    window.addEventListener('keydown', keys)
    return () => window.removeEventListener('keydown', keys)
  }, [playback, toggleFullscreen, onTheatre, wake, seekStep])

  const showControls = active || !media.playing || menuOpen
  return (
    <div ref={box} onPointerMove={wake} onPointerDown={wake} onAnimationEnd={(e) => e.target === e.currentTarget && setSettle('')}
      className={`${settle} group/player relative w-full overflow-hidden bg-black ${fullscreen ? 'h-dvh' : short ? 'aspect-[9/16] rounded-2xl' : 'aspect-video rounded-xl'} transition-[border-radius] duration-300 ${showControls ? '' : 'cursor-none'}`}>
      <video ref={(el) => { element.current = el; setVideo(el) }} playsInline className="capy-video size-full" onClick={() => video && control.toggle(video)}
        onDoubleClick={toggleFullscreen} />
      {audioOnly && !failure && <AudioOnly videoId={videoId} playing={media.playing} label={t('audioOnly')} />}
      {media.waiting && !failure && (
        <div className="pointer-events-none absolute inset-0 grid place-items-center">
          <div className="size-12 animate-spin rounded-full border-[3px] border-white/25 border-t-[var(--tangerine)]" />
        </div>
      )}
      <Captions video={video} lifted={showControls} />
      {counting && next && onNext && <UpNext video={next} onPlay={onNext} label={t('upNext')} cancel={t('cancel')} />}
      {!media.playing && !media.waiting && !failure && !counting && (
        <button onClick={() => void element.current?.play()} aria-label={t('play')}
          className="press absolute left-1/2 top-1/2 grid size-18 -translate-x-1/2 -translate-y-1/2 place-items-center rounded-full bg-black/35 text-white backdrop-blur-xl">
          <Icon name="play" solid size={34} />
        </button>
      )}
      {failure && (
        <p className="absolute inset-0 grid place-items-center p-6 text-center text-[15px] text-white/85">
          {failure.reason ? t('playErrorReason', failure.reason) : t('playError')}
        </p>
      )}
      {notice && <p role="status" className="absolute left-4 top-4 rounded-full bg-black/55 px-4 py-2 text-[13px] font-semibold text-white backdrop-blur-xl">{notice}</p>}
      <Controls video={video} playback={playback} media={media} chapters={chapters} segments={segments}
        fullscreen={fullscreen} theatre={theatre} visible={showControls && !counting} onFullscreen={toggleFullscreen} onTheatre={onTheatre} onMenu={setMenuOpen}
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
    <div className={`pointer-events-none absolute inset-x-0 flex justify-center px-[8%] transition-[bottom] duration-300 ${lifted ? 'bottom-24' : 'bottom-[6%]'}`}>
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
    if (left <= 0) { onPlay(); return }
    const timer = setTimeout(() => setLeft(left - 1), 1000)
    return () => clearTimeout(timer)
  }, [left, stopped, onPlay])
  if (stopped) return null
  return (
    <div className="absolute inset-0 grid place-items-center bg-black/55 backdrop-blur-md">
      <div className="flex w-[380px] flex-col gap-3 text-white">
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
          <button onClick={() => setStopped(true)} className="press h-9 flex-1 rounded-full bg-white/15 text-[13.5px] font-semibold hover:bg-white/25">{cancel}</button>
          <button onClick={onPlay} className="press h-9 flex-1 rounded-full bg-white text-[13.5px] font-semibold text-black">{label}</button>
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
      <div className="absolute top-[6%] flex items-center gap-2.5 rounded-full bg-black/40 px-4 py-2 text-[13px] font-semibold text-white backdrop-blur-xl">
        <Icon name="headphones" size={16} className="text-[var(--tangerine)]" />{label}
      </div>
    </div>
  )
}

const BARS = 72
