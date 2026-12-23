import { useEffect, useState, type RefObject } from 'react'

export interface MediaState {
  playing: boolean
  waiting: boolean
  duration: number
  volume: number
  muted: boolean
  rate: number
  ended: boolean
}

const EMPTY: MediaState = { playing: false, waiting: true, duration: 0, volume: 1, muted: false, rate: 1, ended: false }
const EVENTS = ['play', 'pause', 'playing', 'waiting', 'canplay', 'durationchange', 'volumechange', 'ratechange', 'ended', 'seeking', 'seeked', 'loadedmetadata', 'emptied'] as const

/** The video element's state as React state. Its time is apart (useClock): it changes all the time. */
export function useMedia(element: RefObject<HTMLVideoElement | null>): MediaState {
  const [state, setState] = useState(EMPTY)
  useEffect(() => {
    const video = element.current
    if (!video) return
    const read = () => {
      const next: MediaState = {
        playing: !video.paused, waiting: video.readyState < 3 && !video.paused, duration: Number.isFinite(video.duration) ? video.duration : 0,
        volume: video.volume, muted: video.muted, rate: video.playbackRate, ended: video.ended,
      }
      setState((now) => ((Object.keys(next) as (keyof MediaState)[]).every((key) => now[key] === next[key]) ? now : next))
    }
    EVENTS.forEach((name) => video.addEventListener(name, read))
    return () => EVENTS.forEach((name) => video.removeEventListener(name, read))
  }, [element])
  return state
}

/** Where the video is and how far it has loaded, for the seek bar and the clock beside it. */
export function useClock(video: HTMLVideoElement): { time: number; buffered: number } {
  const [clock, setClock] = useState({ time: video.currentTime, buffered: 0 })
  useEffect(() => {
    const read = () => {
      let buffered = 0
      for (let i = 0; i < video.buffered.length; i++) {
        if (video.buffered.start(i) <= video.currentTime + 0.5) buffered = Math.max(buffered, video.buffered.end(i))
      }
      setClock({ time: video.currentTime, buffered })
    }
    const events = ['timeupdate', 'progress', 'seeking', 'emptied'] as const
    events.forEach((name) => video.addEventListener(name, read))
    return () => events.forEach((name) => video.removeEventListener(name, read))
  }, [video])
  return clock
}
