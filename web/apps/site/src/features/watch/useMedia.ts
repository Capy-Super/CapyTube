import { useEffect, useState, type RefObject } from 'react'

export interface MediaState {
  playing: boolean
  waiting: boolean
  time: number
  duration: number
  /** Seconds buffered ahead of [time]'s range end. */
  buffered: number
  volume: number
  muted: boolean
  rate: number
  ended: boolean
}

const EMPTY: MediaState = { playing: false, waiting: true, time: 0, duration: 0, buffered: 0, volume: 1, muted: false, rate: 1, ended: false }
const EVENTS = ['play', 'pause', 'playing', 'waiting', 'timeupdate', 'durationchange', 'progress', 'volumechange', 'ratechange', 'ended', 'seeking', 'seeked', 'loadedmetadata'] as const

/** The video element's state as React state, updated from its own events. */
export function useMedia(element: RefObject<HTMLVideoElement | null>): MediaState {
  const [state, setState] = useState(EMPTY)
  useEffect(() => {
    const video = element.current
    if (!video) return
    const read = () => {
      let buffered = 0
      for (let i = 0; i < video.buffered.length; i++) {
        if (video.buffered.start(i) <= video.currentTime + 0.5) buffered = Math.max(buffered, video.buffered.end(i))
      }
      setState({
        playing: !video.paused, waiting: video.readyState < 3 && !video.paused, time: video.currentTime,
        duration: Number.isFinite(video.duration) ? video.duration : 0, buffered,
        volume: video.volume, muted: video.muted, rate: video.playbackRate, ended: video.ended,
      })
    }
    EVENTS.forEach((name) => video.addEventListener(name, read))
    return () => EVENTS.forEach((name) => video.removeEventListener(name, read))
  }, [element])
  return state
}
