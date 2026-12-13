import { useEffect, useRef, useState } from 'react'
import { clock, type Chapter } from '@capytube/core'
import type { Segment } from '@capytube/youtube'
import { useT } from '../../i18n'

const WAVE_LENGTH = 30
const WAVE_HEIGHT = 3.2

/**
 * The seek bar. The part already played is a wave whose crests stand still along the bar, as in
 * the Android app: it only grows as the time reaches further, and keeps its shape when paused.
 * Chapters cut the bar; skipped segments are tinted.
 */
export function SeekBar({ time, duration, buffered, chapters, segments, onSeek }: {
  time: number
  duration: number
  buffered: number
  chapters: Chapter[]
  segments: Segment[]
  onSeek(seconds: number): void
}) {
  const t = useT()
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
  const at = (clientX: number) => {
    const box = bar.current!.getBoundingClientRect()
    return part(((clientX - box.left) / box.width) * duration) * duration
  }
  const shown = drag ?? time
  const head = part(shown) * width
  const chapterAt = (seconds: number) => [...chapters].reverse().find((c) => c.start <= seconds)?.title

  return (
    <div className="group relative h-6 cursor-pointer touch-none select-none" ref={bar}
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
      onPointerUp={(e) => { if (drag !== null) onSeek(at(e.clientX)); setDrag(null) }}>
      <svg className="absolute inset-0 size-full overflow-visible" aria-hidden="true">
        <line x1={0} x2={width} y1="50%" y2="50%" stroke="rgb(255 255 255 / 0.28)" strokeWidth={4} strokeLinecap="round" />
        <line x1={0} x2={part(buffered) * width} y1="50%" y2="50%" stroke="rgb(255 255 255 / 0.32)" strokeWidth={4} strokeLinecap="round" />
        {segments.map((s) => (
          <line key={s.start} x1={part(s.start) * width} x2={part(s.end) * width} y1="50%" y2="50%" stroke="#7bd88f" strokeOpacity={0.85} strokeWidth={4} />
        ))}
        <path d={wave(head)} fill="none" stroke="var(--tangerine)" strokeWidth={4} strokeLinecap="round" strokeLinejoin="round" transform="translate(0 12)" />
        {chapters.slice(1).map((c) => <rect key={c.start} x={part(c.start) * width - 1} y={9} width={2} height={6} fill="rgb(0 0 0 / 0.7)" />)}
        <rect x={Math.max(0, head - 2)} y={3} width={4} height={18} rx={2} fill="var(--tangerine)" className="transition-transform group-hover:scale-y-110" />
      </svg>
      {hover !== null && (
        <span className="pointer-events-none absolute bottom-7 -translate-x-1/2 rounded-lg bg-black/75 px-2 py-1 text-[12px] font-semibold tabular-nums text-white backdrop-blur"
          style={{ left: Math.min(width - 30, Math.max(30, part(hover) * width)) }}>
          {chapterAt(hover) && <span className="block max-w-48 truncate font-normal">{chapterAt(hover)}</span>}
          {clock(hover)}
        </span>
      )}
    </div>
  )
}

/** The wave from the left edge to [end]: fixed crests, flattening just before the head. */
function wave(end: number): string {
  if (end <= 2) return ''
  let d = ''
  for (let x = 2; x <= end; x += 3) {
    const taper = Math.min(1, Math.max(0, (end - x) / (WAVE_LENGTH * 0.7)))
    const y = WAVE_HEIGHT * taper * Math.sin((x / WAVE_LENGTH) * Math.PI * 2)
    d += `${d ? 'L' : 'M'}${x.toFixed(1)},${y.toFixed(2)}`
  }
  return `${d}L${end.toFixed(1)},0`
}
