import shaka from 'shaka-player/dist/shaka-player.compiled'
import { Constants, Utils, YT } from 'youtubei.js/web'
import { SabrStreamingAdapter } from 'googlevideo/sabr-streaming-adapter'
import { buildSabrFormat } from 'googlevideo/utils'
import { createColdStartToken } from 'bgutils-js/webpo'
import type { YouTube } from '../client'
import { ShakaPlayerAdapter } from './ShakaPlayerAdapter'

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
  onError?(error: unknown): void
}

let polyfilled = false

export async function play(yt: YouTube, videoId: string, element: HTMLVideoElement, options: PlaybackOptions = {}): Promise<Playback> {
  if (!polyfilled) {
    shaka.polyfill.installAll()
    polyfilled = true
  }
  const innertube = await yt.guest()
  const request = (reload?: unknown) => innertube.actions.execute('/player', {
    videoId, contentCheckOk: true, racyCheckOk: true, client: 'VISIONOS',
    playbackContext: {
      contentPlaybackContext: { signatureTimestamp: innertube.session.player?.signature_timestamp },
      ...(reload ? { reloadPlaybackContext: reload } : {}),
    },
  })
  const cpn = Utils.generateRandomString(16)
  const info = new YT.VideoInfo([await request()], innertube.actions, cpn)
  const status = info.playability_status
  if (status?.status !== 'OK' || !info.streaming_data) throw new PlaybackError(status?.status ?? 'UNPLAYABLE', status?.reason)

  const player = new shaka.Player()
  player.configure({
    // No sharper than the player shows (full screen raises it), as YouTube does: no 4K for a small window.
    abr: { enabled: true, restrictToElementSize: true },
    streaming: { bufferingGoal: 120, rebufferingGoal: 2 },
    // A codec this computer decodes in hardware, as YouTube's own player does. Left to itself
    // Shaka takes the smallest stream (AV1), which most PCs decode only on the CPU: dropped
    // frames, seeking that never ends. (Shaka's preferredDecodingAttributes would do this, but
    // it breaks on streams without video: sound only, some Mixes.)
    preferredVideo: [{ codec: await hardwareCodec(), label: '', role: '', language: '', hdrLevel: '', layout: '' }],
  })
  await player.attach(element)
  player.addEventListener('error', (event) => options.onError?.((event as unknown as { detail: unknown }).detail))

  const client = innertube.session.context.client
  const adapter = new SabrStreamingAdapter({
    playerAdapter: new ShakaPlayerAdapter(yt.transport.fetch, yt.transport.media),
    clientInfo: {
      osName: client.osName,
      osVersion: client.osVersion,
      clientName: Number.parseInt(Constants.CLIENT_NAME_IDS[client.clientName as keyof typeof Constants.CLIENT_NAME_IDS], 10),
      clientVersion: client.clientVersion,
    },
  })
  let token: string | undefined
  let minting = false
  adapter.onMintPoToken(async () => {
    if (!token && !minting) {
      minting = true
      yt.transport.mint([videoId]).then(([made]) => (token = made), options.onError).finally(() => (minting = false))
    }
    return token ?? createColdStartToken(videoId)
  })
  adapter.onReloadPlayerResponse(async (context) => {
    const again = new YT.VideoInfo([await request(context)], innertube.actions, cpn)
    adapter.setStreamingURL(await innertube.session.player!.decipher(again.streaming_data?.server_abr_streaming_url))
    adapter.setUstreamerConfig(again.player_config?.media_common_config.media_ustreamer_request_config?.video_playback_ustreamer_config)
  })
  adapter.attach(player)

  const streaming = info.streaming_data
  if (info.basic_info.is_live) {
    await player.load(streaming.dash_manifest_url ? `${streaming.dash_manifest_url}/mpd_version/7` : streaming.hls_manifest_url!)
  } else {
    adapter.setStreamingURL(await innertube.session.player!.decipher(streaming.server_abr_streaming_url))
    adapter.setUstreamerConfig(info.player_config?.media_common_config.media_ustreamer_request_config?.video_playback_ustreamer_config)
    adapter.setServerAbrFormats(streaming.adaptive_formats.map(buildSabrFormat))
    const manifest = await info.toDash({ manifest_options: { is_sabr: true, captions_format: 'vtt', include_thumbnails: false } })
    await player.load(`data:application/dash+xml;base64,${toBase64(options.audioOnly ? withoutVideo(manifest) : manifest)}`, options.start)
  }

  return {
    player,
    async destroy() {
      adapter.dispose()
      await player.destroy()
    },
  }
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
