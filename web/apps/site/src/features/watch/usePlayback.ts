import { useEffect, useRef, useState, type RefObject } from 'react'
import type { Playback } from '@capytube/youtube/playback'
import { useYouTube } from '../../shared/youtube'
import { useSettings } from '../../settings/store'

/**
 * Plays [videoId] in [element] and gives back the running playback, or why it failed. One player
 * at a time: each start waits until the previous one is gone, so two never share the element.
 * Switching sound-only on or off starts the same video again where it was.
 */
export function usePlayback(element: RefObject<HTMLVideoElement | null>, videoId: string, start?: number) {
  const yt = useYouTube()
  const [playback, setPlayback] = useState<Playback | null>(null)
  const [failure, setFailure] = useState<{ reason?: string } | null>(null)
  const queue = useRef<Promise<unknown>>(Promise.resolve())
  const audioOnly = useSettings((s) => s.audioOnly)
  const last = useRef<{ id: string; at: number } | null>(null)

  useEffect(() => {
    const video = element.current
    if (!video) return
    let mine: Playback | null = null
    let gone = false
    const from = last.current?.id === videoId ? last.current.at : start
    queue.current = queue.current.then(async () => {
      if (gone) return
      setFailure(null)
      try {
        // The player stack is large and only needed here, so it loads with the first video.
        const { play } = await import('@capytube/youtube/playback')
        mine = await play(yt, videoId, video, { start: from, audioOnly, onError: (e) => console.warn('CapyTube player', JSON.stringify(e)?.slice(0, 300) ?? e) })
        if (gone) return
        setPlayback(mine)
        await video.play().catch(() => undefined)
      } catch (e) {
        console.warn('CapyTube play failed', e instanceof Error ? `${e.name}: ${e.message}` : JSON.stringify(e)?.slice(0, 500))
        if (!gone) setFailure({ reason: (e as { reason?: string } | null)?.reason })
      }
    })
    return () => {
      gone = true
      last.current = { id: videoId, at: video.currentTime }
      setPlayback(null)
      queue.current = queue.current.then(() => mine?.destroy())
    }
  }, [yt, element, videoId, start, audioOnly])

  return { playback, failure }
}
