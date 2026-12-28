import { useEffect, useRef, useState } from 'react'
import { clock, frameAt, type Chapter, type Storyboard } from '@capytube/core'
import type { Segment } from '@capytube/youtube'
import { useT } from '../../i18n'
import { useClock } from './useMedia'

/** How wide the seek picture is shown. */
const PICTURE = 192

/**
 * The seek bar: one plain line, a little thicker under the pointer, with a round knob. Chapters cut
 * it, skipped segments are tinted, and pointing at it shows the picture and time of that moment.
 */
export function SeekBar({ video, duration, chapters, segments, storyboard, onSeek }: {
  video: HTMLVideoElement
  duration: number
  chapters: Chapter[]
  segments: Segment[]
  storyboard?: Storyboard
  onSeek(seconds: number): void
}) {
  const t = useT()
  const { time, buffered } = useClock(video)
  const bar = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(0)
  const [hover, setHover] = useState<number | null>(null)
  const [drag, setDrag] = useState<number | null>(null)

  useEffect(() => {
    const element = bar.current
    if (!element) return
    const observer = new ResizeObserver(([entry]) => setWidth(entry?.contentRect.width ?? 0))
    observer.observe(element)
    return () => observer.disconnect()
  }, [])

  const part = (seconds: number) => (duration > 0 ? Math.min(1, Math.max(0, seconds / duration)) : 0)
  const percent = (seconds: number) => `${part(seconds) * 100}%`
  const at = (clientX: number) => {
    const box = bar.current!.getBoundingClientRect()
    return part(((clientX - box.left) / box.width) * duration) * duration
  }
  const shown = drag ?? time
  const pointed = drag ?? hover
  const chapter = pointed === null ? undefined : chapters.findLast((c) => c.start <= pointed)?.title
  const half = (storyboard ? PICTURE : 60) / 2

  return (
    <div className="group/seek relative h-6 pointer-coarse:h-9 cursor-pointer touch-none select-none rounded-md" ref={bar}
      role="slider" aria-label={t('seek')} aria-valuemin={0} aria-valuemax={Math.round(duration)} aria-valuenow={Math.round(shown)} aria-valuetext={clock(shown)} tabIndex={0}
      onKeyDown={(e) => {
        if (e.key === 'ArrowLeft') onSeek(Math.max(0, time - 5))
        else if (e.key === 'ArrowRight') onSeek(Math.min(duration, time + 5))
        else return
        e.preventDefault()
        e.stopPropagation()
      }}
      onPointerMove={(e) => { setHover(at(e.clientX)); if (drag !== null) setDrag(at(e.clientX)) }}
      onPointerLeave={() => setHover(null)}
      onPointerDown={(e) => { e.currentTarget.setPointerCapture(e.pointerId); setDrag(at(e.clientX)) }}
      onPointerCancel={() => setDrag(null)}
      onPointerUp={(e) => { if (drag !== null) onSeek(at(e.clientX)); setDrag(null) }}>
      <div className={`absolute inset-x-0 top-1/2 h-1 -translate-y-1/2 overflow-hidden rounded-full bg-white/25 transition-[height] duration-150 group-hover/seek:h-1.5 ${drag === null ? '' : '!h-1.5'}`}>
        <div className="absolute inset-y-0 left-0 bg-white/30" style={{ width: percent(buffered) }} />
        {segments.map((s) => <div key={s.start} className="absolute inset-y-0 bg-[#7bd88f]/85" style={{ left: percent(s.start), width: percent(s.end - s.start) }} />)}
        <div className="absolute inset-y-0 left-0 bg-[var(--tangerine)]" style={{ width: percent(shown) }} />
        {chapters.slice(1).map((c) => <div key={c.start} className="absolute inset-y-0 w-0.5 -translate-x-1/2 bg-black/70" style={{ left: percent(c.start) }} />)}
      </div>
      <div className={`absolute top-1/2 size-3.5 -translate-1/2 rounded-full bg-white shadow-[0_1px_4px_rgb(0_0_0/0.45)] transition-[scale] duration-150 group-hover/seek:scale-100 group-focus-visible/seek:scale-100 ${drag === null ? 'scale-0' : 'scale-110'}`} style={{ left: percent(shown) }} />
      {pointed !== null && duration > 0 && (
        <div className="pointer-events-none absolute bottom-8 flex -translate-x-1/2 flex-col items-center gap-1.5" style={{ left: Math.min(width - half, Math.max(half, part(pointed) * width)) }}>
          {storyboard && <Picture storyboard={storyboard} at={pointed} />}
          <span className="rounded-md bg-black/75 px-2 py-0.5 text-center text-[12px] font-semibold tabular-nums text-white">
            {chapter && <span className="block max-w-48 truncate font-normal">{chapter}</span>}
            {clock(pointed)}
          </span>
        </div>
      )}
    </div>
  )
}

/** One picture of a storyboard sheet, drawn at the sheet's own size and scaled down: the last sheet is cut short, so no size can be assumed. */
function Picture({ storyboard: board, at }: { storyboard: Storyboard; at: number }) {
  const { sheet, x, y } = frameAt(board, at)
  const scale = PICTURE / board.width
  return (
    <div data-seek-picture className="overflow-hidden rounded-lg bg-black/60 shadow-[0_0_0_1px_rgb(255_255_255/0.35),0_8px_24px_rgb(0_0_0/0.45)]" style={{ width: PICTURE, height: board.height * scale }}>
      <div style={{ width: board.width, height: board.height, transform: `scale(${scale})`, transformOrigin: '0 0', background: `url("${sheet}") -${x}px -${y}px no-repeat` }} />
    </div>
  )
}
