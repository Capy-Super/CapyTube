import { useCallback, useEffect, useRef, useState, type RefObject } from 'react'
import type { Playback } from '@capytube/youtube/playback'
import { useYouTube } from '../../shared/youtube'
import { account } from '../../platform'
import { note } from '../../shared/diagnostics'
import { useSettings } from '../../settings/store'

/** Why a video does not play: YouTube's own [reason] ([signIn]: it asks for an account), or the connection was [lost]. */
export interface Failure { reason?: string; signIn?: boolean; lost?: boolean }

/** Seconds before each new start when playback is lost; after the last one the viewer is asked. */
const RESTARTS = [0, 3]
const SPEED = 'capytube-bandwidth'
/** Having played this many seconds since the last new start, the next trouble counts as new. */
const WELL_AGAIN = 20

/**
 * Plays [videoId] in [element] and gives back the running playback, or why it failed. One player
 * at a time: each start waits until the previous one is gone, so two never share the element.
 * Switching sound-only on or off starts the same video again where it was; so does losing the
 * connection, twice, and [retry].
 */
export function usePlayback(element: RefObject<HTMLVideoElement | null>, videoId: string, start?: number) {
  const yt = useYouTube()
  const [playback, setPlayback] = useState<Playback | null>(null)
  const [failure, setFailure] = useState<Failure | null>(null)
  const [loading, setLoading] = useState(true)
  const [round, setRound] = useState(0)
  const queue = useRef<Promise<unknown>>(Promise.resolve())
  const audioOnly = useSettings((s) => s.audioOnly)
  const last = useRef<{ id: string; at: number } | null>(null)
  /** New starts so far for this video, and where the last one began. */
  const restarts = useRef({ id: videoId, count: 0, at: 0 })

  useEffect(() => {
    const video = element.current
    if (!video || !videoId) return
    const abort = new AbortController()
    let mine: Playback | null = null
    let timer = 0
    if (restarts.current.id !== videoId) restarts.current = { id: videoId, count: 0, at: 0 }
    const from = last.current?.id === videoId ? last.current.at : start
    // Kept as it goes: the element forgets its time as soon as a player lets go of it.
    const remember = () => { if (video.currentTime > 0) last.current = { id: videoId, at: video.currentTime } }
    video.addEventListener('timeupdate', remember)
    video.addEventListener('seeking', remember)

    const lost = (why: string) => {
      if (abort.signal.aborted) return
      const again = restarts.current
      if (video.currentTime - again.at > WELL_AGAIN) again.count = 0
      const wait = RESTARTS[again.count++]
      again.at = last.current?.id === videoId ? last.current.at : 0
      note(`playback lost: ${why}, ${wait === undefined ? 'asking the viewer' : `starting over in ${wait} s`}`)
      setLoading(wait !== undefined)
      if (wait === undefined) {
        setPlayback(null)
        setFailure({ lost: true })
        abort.abort()
      } else timer = window.setTimeout(() => setRound((n) => n + 1), wait * 1000)
    }

    queue.current = queue.current.then(async () => {
      if (abort.signal.aborted) return
      setFailure(null)
      setLoading(true)
      const began = performance.now()
      try {
        // The player stack is large and only needed here, so it loads with the first video.
        const { play } = await import('@capytube/youtube/playback')
        mine = await play(yt, videoId, video, {
          start: from, audioOnly, bandwidth: Number(localStorage.getItem(SPEED)) || undefined, safe: restarts.current.count > 1, signal: abort.signal, onLost: lost, onNote: note,
          onError: (e) => { const { code, category, severity } = (e ?? {}) as Record<string, unknown>; note(`player error ${code ?? String(e)} (${category}, ${severity})`) },
        })
        if (abort.signal.aborted) return
        setPlayback(mine)
        setLoading(false)
        note(`loaded in ${Math.round(performance.now() - began)} ms`)
        await video.play().catch(() => undefined)
      } catch (e) {
        if (abort.signal.aborted) return
        const { reason, status, code, message } = (e ?? {}) as { reason?: string; status?: string; code?: number; message?: string }
        note(`could not start: ${status ?? code ?? message}`)
        // YouTube's own answer stays the same however often it is asked; anything else may pass.
        if (status) { setLoading(false); setFailure({ reason, signIn: status === 'LOGIN_REQUIRED' }) } else lost('no start')
      }
    })
    return () => {
      remember()
      // A little less than measured, so a slower day does not begin with a wait.
      const measured = mine?.player.getStats().estimatedBandwidth
      if (measured) localStorage.setItem(SPEED, String(Math.round(measured * 0.7)))
      clearTimeout(timer)
      video.removeEventListener('timeupdate', remember)
      video.removeEventListener('seeking', remember)
      setPlayback(null)
      setLoading(true)
      abort.abort()
      queue.current = queue.current.then(() => mine?.destroy()).catch(() => undefined)
    }
  }, [yt, element, videoId, start, audioOnly, round])

  const retry = useCallback(() => {
    restarts.current.count = 0
    setFailure(null)
    setRound((n) => n + 1)
  }, [])
  // The network is back: no need to press anything.
  const lost = Boolean(failure?.lost)
  useEffect(() => {
    if (!lost) return
    window.addEventListener('online', retry)
    return () => window.removeEventListener('online', retry)
  }, [lost, retry])
  // Signed in because the video asked for it: it goes on by itself.
  const signIn = Boolean(failure?.signIn)
  useEffect(() => {
    if (!signIn) return
    const off = account?.onChange((signedIn) => { if (signedIn) retry() })
    return () => void off?.then((stop) => stop())
  }, [signIn, retry])

  return { playback, failure, loading: loading && !failure, retry }
}
