import type { Playback } from '@capytube/youtube/playback'

/** What the controls do to the video element, in one place. */
export const control = {
  toggle(video: HTMLVideoElement) {
    if (video.paused) void video.play()
    else video.pause()
  },
  seek(video: HTMLVideoElement, seconds: number) {
    video.currentTime = Math.min(Math.max(0, seconds), Number.isFinite(video.duration) ? video.duration : seconds)
  },
  seekBy(video: HTMLVideoElement, seconds: number) {
    control.seek(video, video.currentTime + seconds)
  },
  volume(video: HTMLVideoElement, level: number) {
    video.volume = level
    video.muted = false
  },
  mute(video: HTMLVideoElement) {
    video.muted = !video.muted
  },
  rate(video: HTMLVideoElement, rate: number) {
    video.playbackRate = Math.min(2, Math.max(0.25, rate))
  },
  pictureInPicture(video: HTMLVideoElement) {
    void (document.pictureInPictureElement ? document.exitPictureInPicture() : video.requestPictureInPicture())
  },
}

type ShakaPlayer = Playback['player']
type TextTrack = ReturnType<ShakaPlayer['getTextTracks']>[number]

/** Subtitles: the track shown, or none. */
export const captions = {
  shown(player: ShakaPlayer | undefined): TextTrack | undefined {
    return player?.getTextTracks().find((track) => track.active)
  },
  show(player: ShakaPlayer | undefined, track: TextTrack | null) {
    player?.selectTextTrack(track)
  },
  /** The track in the viewer's language, else the first. */
  preferred(player: ShakaPlayer | undefined): TextTrack | null {
    const texts = player?.getTextTracks() ?? []
    return texts.find((track) => track.language.startsWith(document.documentElement.lang)) ?? texts[0] ?? null
  },
}
