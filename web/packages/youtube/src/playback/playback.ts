import shaka from 'shaka-player/dist/shaka-player.compiled'
import { Constants, Utils, YT } from 'youtubei.js/web'
import { SabrStreamingAdapter } from 'googlevideo/sabr-streaming-adapter'
import { buildSabrFormat } from 'googlevideo/utils'
import { createColdStartToken } from 'bgutils-js/webpo'
import type { YouTube } from '../client'
import { ShakaPlayerAdapter } from './ShakaPlayerAdapter'
import { ownSound } from './formats'
import { loadedAhead, retryAfter, StallWatch } from './recovery'

/**
 * Plays a video the way YouTube's own player does: SABR streaming with the VisionOS client, a
 * cold-start proof-of-origin token at once and a real one, made on youtube.com, soon after.
 * Video comes straight from googlevideo to this page.
 */
export interface Playback {
  player: shaka.Player
  destroy(): Promise<void>
}

export interface PlaybackOptions {
  /** Where to start, in seconds. */
  start?: number
  /** Sound only, no picture (as Piped's "listen"): only audio is fetched. Not for live streams. */
  audioOnly?: boolean
  /** Only a look, perhaps a short one: fetches a few seconds ahead, not two minutes. */
  preview?: boolean
  /** The easiest picture to decode, H.264: for when playback got stuck with another. */
  safe?: boolean
  /** Stops the start, and everything it began, at once: the viewer went elsewhere. */
  signal?: AbortSignal
  onError?(error: unknown): void
  /** The player tried again and could not go on: only starting over can help. Said once. */
  onLost?(why: string): void
  /** One line on what the player is doing, for the diagnostics. */
  onNote?(line: string): void
  /** The network's speed when last measured, in bits a second: the first picture is sharp sooner. */
  bandwidth?: number
}

/** Fetches ahead what the first video needs, so pressing one does not wait for it. */
export function prepare(yt: YouTube) {
  void yt.guest().catch(() => undefined)
  void hardwareCodec()
}

let polyfilled = false

export async function play(yt: YouTube, videoId: string, element: HTMLVideoElement, options: PlaybackOptions = {}): Promise<Playback> {
  if (!polyfilled) {
    shaka.polyfill.installAll()
    polyfilled = true
  }
  const { signal } = options
  let innertube = await unless(signal, yt.guest())
  let as = 'VISIONOS'
  const request = (reload?: unknown) => innertube.actions.execute('/player', {
    videoId, contentCheckOk: true, racyCheckOk: true, client: as,
    playbackContext: {
      contentPlaybackContext: { signatureTimestamp: innertube.session.player?.signature_timestamp },
      ...(reload ? { reloadPlaybackContext: reload } : {}),
    },
  })
  const cpn = Utils.generateRandomString(16)
  const ask = async () => new YT.VideoInfo([await unless(signal, request())], innertube.actions, cpn)
  let info = await ask()
  // YouTube wants to know who is watching ("confirm you're not a bot", an age limit): the viewer's
  // own account, when there is one, as youtube.com would use. The same when it lets a visitor see
  // only the first minute.
  if (info.playability_status?.status === 'LOGIN_REQUIRED' || yt.guestRefused) {
    const account = await unless(signal, yt.innertube())
    if (account.session.logged_in) {
      innertube = account
      // VISIONOS takes no account (400).
      as = 'WEB'
      info = await ask()
      options.onNote?.(`with the account: ${info.playability_status?.status}, streams ${Boolean(info.streaming_data?.server_abr_streaming_url)}`)
    }
  }
  const status = info.playability_status
  if (status?.status !== 'OK' || !info.streaming_data) throw new PlaybackError(status?.status ?? 'UNPLAYABLE', status?.reason)

  const codec = options.safe ? 'avc1' : await hardwareCodec()
  options.onNote?.(`codec ${codec}`)
  const media = new ShakaPlayerAdapter(yt.transport.fetch, yt.transport.media)
  const client = innertube.session.context.client
  const adapter = new SabrStreamingAdapter({
    playerAdapter: media,
    clientInfo: {
      osName: client.osName,
      osVersion: client.osVersion,
      clientName: Number.parseInt(Constants.CLIENT_NAME_IDS[client.clientName as keyof typeof Constants.CLIENT_NAME_IDS], 10),
      clientVersion: client.clientVersion,
    },
  })
  const player = new shaka.Player()

  let over: Promise<void> | undefined
  let timer: ReturnType<typeof setInterval> | undefined
  const destroy = () => (over ??= (async () => {
    clearInterval(timer)
    signal?.removeEventListener('abort', destroy)
    adapter.dispose()
    await player.destroy()
  })())
  signal?.addEventListener('abort', destroy)
  const lost = (why: string) => {
    if (over || !timer) return
    clearInterval(timer)
    timer = undefined
    options.onLost?.(why)
  }

  try {
    let failures = 0
    let reloads = 0
    let refused = false
    const ahead = () => loadedAhead(element.buffered, element.currentTime)
    player.configure({
      // No sharper than the player shows (full screen raises it), as YouTube does: no 4K for a small window.
      abr: { enabled: true, restrictToElementSize: true, ...(options.bandwidth ? { defaultBandwidthEstimate: options.bandwidth } : {}) },
      streaming: {
        bufferingGoal: options.preview ? 10 : 120,
        // Little is enough to begin; after that, two seconds, so a slow line does not stutter.
        rebufferingGoal: 0.8,
        retryParameters: { maxAttempts: 2, baseDelay: 400, backoffFactor: 2, fuzzFactor: 0.5, timeout: 30_000, stallTimeout: 0, connectionTimeout: 0 },
        // Shaka would set aside each quality that failed for 30 s, though all come from one address.
        // With none left, a request names no sound or picture and YouTube refuses it (sabr.no_audio_selected).
        maxDisabledTime: 0,
        // Left alone, Shaka stops for good at the first piece of a recorded video that fails.
        failureCallback: (error: shaka.util.Error) => {
          const wait = retryAfter(failures++, error.code === shaka.util.Error.Code.BAD_HTTP_STATUS ? (error.data[1] as number) : undefined, ahead())
          options.onNote?.(`piece failed (${error.code}), ${wait === null ? 'giving up' : `again in ${wait.toFixed(1)} s`}`)
          if (wait === null) {
            if (refused) {
              yt.guestRefused = true
              yt.forgetGuest()
            }
            lost(refused ? 'refused by YouTube' : `error ${error.code}`)
          } else player.retryStreaming(wait)
        },
      },
      // A codec this computer decodes in hardware, as YouTube's own player does. Left to itself
      // Shaka takes the smallest stream (AV1), which most PCs decode only on the CPU: dropped
      // frames, seeking that never ends. (Shaka's preferredDecodingAttributes would do this, but
      // it breaks on streams without video: sound only, some Mixes.)
      preferredVideo: [{ codec, label: '', role: '', language: '', hdrLevel: '', layout: '' }],
    })
    await player.attach(element)
    player.addEventListener('error', (event) => options.onError?.((event as unknown as { detail: unknown }).detail))

    let token: string | undefined
    let minting = false
    adapter.onMintPoToken(async () => {
      if (!token && !minting) {
        minting = true
        yt.transport.mint([videoId]).then(([made]) => { token = made; options.onNote?.('token made') }, (error: unknown) => {
          options.onNote?.(`token failed: ${error instanceof Error ? error.message : String(error)}`)
          options.onError?.(error)
        }).finally(() => (minting = false))
      }
      return token ?? createColdStartToken(videoId)
    })
    // YouTube stops after the first minute: this visitor will not get more, of any video. Another
    // one takes over while what is loaded plays on; if that is refused too, the account (above).
    let renewed = false
    media.onTrouble = (isRefused, error) => {
      if (error) options.onNote?.(`YouTube's error: ${error}`)
      if (!isRefused || over) return
      refused = true
      if (renewed || as !== 'VISIONOS') return
      renewed = true
      options.onNote?.(`YouTube refuses more video, ${Math.round(ahead())} s left: a new session`)
      yt.forgetGuest()
      void (async () => {
        innertube = await yt.guest()
        const { streaming_data, player_config } = await ask()
        const url = await innertube.session.player!.decipher(streaming_data?.server_abr_streaming_url)
        if (over) return
        adapter.setStreamingURL(url)
        adapter.setUstreamerConfig(player_config?.media_common_config.media_ustreamer_request_config?.video_playback_ustreamer_config)
        refused = false
        player.retryStreaming()
      })().catch((error: unknown) => options.onNote?.(`no new session: ${error instanceof Error ? error.message : String(error)}`))
    }
    adapter.onReloadPlayerResponse(async (context) => {
      options.onNote?.('YouTube asked for a reload')
      // One reload can lead to the next for ever, with no video in between.
      if (++reloads > 6) throw new Error('reloads without video')
      const again = new YT.VideoInfo([await request(context)], innertube.actions, cpn)
      adapter.setStreamingURL(await innertube.session.player!.decipher(again.streaming_data?.server_abr_streaming_url))
      adapter.setUstreamerConfig(again.player_config?.media_common_config.media_ustreamer_request_config?.video_playback_ustreamer_config)
    })
    adapter.attach(player)

    // Every second: is it moving? Runs while loading too, since the first pieces can also hang.
    const watch = new StallWatch()
    let loading = true
    let at = element.currentTime
    let loaded = 0
    timer = setInterval(() => {
      // Only new video counts as well again: what was loaded before plays on through any trouble.
      const end = element.currentTime + ahead()
      if (end > loaded + 0.5) {
        failures = reloads = 0
        refused = false
      }
      loaded = end
      at = element.currentTime
      if (watch.stuck(performance.now(), { wanted: loading || (!element.paused && !element.ended), at, bytes: media.received })) lost('stood still')
    }, 1000)

    const streaming = info.streaming_data
    if (info.basic_info.is_live) {
      let live = streaming.dash_manifest_url ? `${streaming.dash_manifest_url}/mpd_version/7` : streaming.hls_manifest_url!
      // As WEB, a live stream's address has the scrambled "n" in its path, where decipher() does not look.
      const n = as === 'WEB' && /\/n\/([^/]+)/.exec(live)?.[1]
      if (n) live = live.replace(`/n/${n}`, `/n/${new URL(await innertube.session.player!.decipher(`https://www.youtube.com/?n=${n}`)).searchParams.get('n')}`)
      await player.load(live)
    } else {
      streaming.adaptive_formats = ownSound(streaming.adaptive_formats)
      adapter.setStreamingURL(await innertube.session.player!.decipher(streaming.server_abr_streaming_url))
      adapter.setUstreamerConfig(info.player_config?.media_common_config.media_ustreamer_request_config?.video_playback_ustreamer_config)
      adapter.setServerAbrFormats(streaming.adaptive_formats.map(buildSabrFormat))
      const manifest = await info.toDash({ manifest_options: { is_sabr: true, captions_format: 'vtt', include_thumbnails: false } })
      await player.load(`data:application/dash+xml;base64,${toBase64(options.audioOnly ? withoutVideo(manifest) : manifest)}`, options.start)
    }
    signal?.throwIfAborted()
    loading = false
    element.addEventListener('playing', () => { if (!over) player.configure('streaming.rebufferingGoal', 2) }, { once: true })
    return { player, destroy }
  } catch (error) {
    // Nothing may be left holding the video element: the next player needs it.
    await destroy()
    throw signal?.aborted ? signal.reason : error
  }
}

/** [work], or an abort as soon as [signal] says so: the caller does not wait for a slow answer it no longer wants. */
function unless<T>(signal: AbortSignal | undefined, work: Promise<T>): Promise<T> {
  if (!signal) return work
  signal.throwIfAborted()
  return new Promise((resolve, reject) => {
    signal.addEventListener('abort', () => reject(signal.reason as Error), { once: true })
    work.then(resolve, reject)
  })
}

let hardware: Promise<string> | undefined

/**
 * The first of AV1, VP9 and H.264 this computer plays at 1080p without strain, as the codec
 * prefix in the manifest; H.264 when none is power-efficient, as it is the lightest on the CPU.
 */
function hardwareCodec(): Promise<string> {
  hardware ??= (async () => {
    const candidates: [string, string][] = [['av01', 'video/mp4; codecs="av01.0.08M.08"'], ['vp9', 'video/webm; codecs="vp9"'], ['avc1', 'video/mp4; codecs="avc1.640028"']]
    for (const [codec, contentType] of candidates) {
      const info = await navigator.mediaCapabilities
        .decodingInfo({ type: 'media-source', video: { contentType, width: 1920, height: 1080, bitrate: 4_000_000, framerate: 30 } })
        .catch(() => null)
      if (info?.supported && info.powerEfficient) return codec
    }
    return 'avc1'
  })()
  return hardware
}

export class PlaybackError extends Error {
  constructor(readonly status: string, readonly reason?: string) {
    super(reason ?? status)
  }
}

/** The manifest with its video tracks taken out, so the player asks only for audio. */
function withoutVideo(manifest: string): string {
  const doc = new DOMParser().parseFromString(manifest, 'application/xml')
  for (const set of [...doc.querySelectorAll('AdaptationSet')]) {
    const type = set.getAttribute('contentType') ?? set.getAttribute('mimeType') ?? set.querySelector('Representation')?.getAttribute('mimeType') ?? ''
    if (type.startsWith('video')) set.remove()
  }
  return new XMLSerializer().serializeToString(doc)
}

function toBase64(text: string): string {
  const bytes = new TextEncoder().encode(text)
  let binary = ''
  for (const byte of bytes) binary += String.fromCharCode(byte)
  return btoa(binary)
}
