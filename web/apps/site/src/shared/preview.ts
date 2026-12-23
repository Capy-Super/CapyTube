import { useEffect, type RefObject } from 'react'
import { useYouTube } from './youtube'

/** Plays [videoId] in [element], from its start and without sound, for as long as the caller is on screen. */
export function usePreview(element: RefObject<HTMLVideoElement | null>, videoId: string) {
  const yt = useYouTube()
  useEffect(() => {
    const video = element.current!
    const abort = new AbortController()
    void (async () => {
      const { play } = await import('@capytube/youtube/playback')
      if (abort.signal.aborted) return
      await play(yt, videoId, video, { preview: true, signal: abort.signal })
      await video.play()
      // One that cannot play, or was left already, simply keeps its picture.
    })().catch(() => undefined)
    return () => abort.abort()
  }, [yt, element, videoId])
}
