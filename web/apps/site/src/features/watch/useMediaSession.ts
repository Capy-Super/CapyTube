import { useEffect } from 'react'
import type { Video } from '@capytube/core'
import { control } from './video'

/** Tells Windows what plays, so its media keys and panel show and control it. */
export function useMediaSession(video: HTMLVideoElement | null, about: Video | undefined, step: number, onNext?: () => void) {
  useEffect(() => {
    if (!about) return
    navigator.mediaSession.metadata = new MediaMetadata({ title: about.title, artist: about.channel.name, artwork: [{ src: `https://i.ytimg.com/vi/${about.id}/hqdefault.jpg`, sizes: '480x360', type: 'image/jpeg' }] })
    return () => { navigator.mediaSession.metadata = null }
  }, [about])
  useEffect(() => {
    if (!video) return
    const does: Partial<Record<MediaSessionAction, MediaSessionActionHandler>> = {
      play: () => void video.play(),
      pause: () => video.pause(),
      seekbackward: (e) => control.seekBy(video, -(e.seekOffset ?? step)),
      seekforward: (e) => control.seekBy(video, e.seekOffset ?? step),
      seekto: (e) => e.seekTime !== undefined && control.seek(video, e.seekTime),
      nexttrack: onNext,
    }
    const actions = Object.keys(does) as MediaSessionAction[]
    actions.forEach((action) => navigator.mediaSession.setActionHandler(action, does[action] ?? null))
    return () => actions.forEach((action) => navigator.mediaSession.setActionHandler(action, null))
  }, [video, step, onNext])
}
