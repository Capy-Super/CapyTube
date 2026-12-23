import { useEffect, useRef, useState } from 'react'
import { usePreview } from '../shared/preview'
import { useSettings } from '../settings/store'

/** How long the pointer rests on a card before its video starts: passing over it starts nothing. */
const REST = 450

/** Whether the pointer rests on a card, and what the card needs to know it. */
export function useResting() {
  const wanted = useSettings((s) => s.previews)
  const [resting, setResting] = useState(false)
  const timer = useRef(0)
  const leave = () => { clearTimeout(timer.current); setResting(false) }
  const enter = (e: React.PointerEvent) => { if (wanted && e.pointerType === 'mouse') timer.current = window.setTimeout(() => setResting(true), REST) }
  useEffect(() => () => clearTimeout(timer.current), [])
  return { resting, hover: { onPointerEnter: enter, onPointerLeave: leave, onClick: leave } }
}

/** The video itself, silent, fading in over its picture as soon as it plays, with a line that says how far. */
export function Preview({ id }: { id: string }) {
  const video = useRef<HTMLVideoElement>(null)
  const line = useRef<HTMLSpanElement>(null)
  const [playing, setPlaying] = useState(false)
  usePreview(video, id)
  return (
    <span className={`absolute inset-0 transition-opacity duration-300 ${playing ? '' : 'opacity-0'}`}>
      <video ref={video} muted playsInline onPlaying={() => setPlaying(true)} className="size-full bg-black object-contain"
        onTimeUpdate={({ currentTarget: v }) => { if (line.current && v.duration) line.current.style.width = `${(v.currentTime / v.duration) * 100}%` }} />
      <span className="absolute inset-x-0 bottom-0 z-1 h-[3px] bg-white/25"><span ref={line} className="block h-full bg-[var(--tangerine)] transition-[width] duration-300 ease-linear" /></span>
    </span>
  )
}
