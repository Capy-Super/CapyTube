/**
 * What the player and the network did lately, for "Copy diagnostics" in Settings: it tells why
 * video stands still on a computer nobody here can look at. Only kinds of events and numbers:
 * never an address, a video, an account or a cookie. Kept in memory, sent nowhere.
 */
const lines: { at: string; text: string; times: number }[] = []
const pieces: { first: number; total: number; bytes: number }[] = []

const keep = <T>(list: T[], item: T, most: number) => { list.push(item); if (list.length > most) list.shift() }
/** Addresses and long keys an error message may carry. */
const clean = (text: string) => text.replace(/[a-z]+:\/\/\S+/gi, '<address>').replace(/[\w-]{24,}/g, '<key>').slice(0, 200)

export function note(line: string) {
  const text = clean(line)
  // Trouble repeats itself: counted, so it does not push out how it began.
  const same = lines.slice(-4).find((l) => l.text === text)
  if (same) same.times++
  else keep(lines, { at: new Date().toISOString().slice(11, 19), text, times: 1 }, 60)
}

/** One request to the video servers: ms to its first byte, ms in all, and its size. */
export function piece(first: number, total: number, bytes: number) {
  keep(pieces, { first, total, bytes }, 100)
}

const middle = (list: number[], at = 0.5) => (list.length ? Math.round([...list].sort((a, b) => a - b)[Math.floor((list.length - 1) * at)]!) : 0)

export async function report(version: string): Promise<string> {
  const plays = async (contentType: string) => {
    const info = await navigator.mediaCapabilities?.decodingInfo({ type: 'media-source', video: { contentType, width: 1920, height: 1080, bitrate: 4_000_000, framerate: 30 } }).catch(() => null)
    return !info?.supported ? 'no' : info.powerEfficient ? 'hardware' : info.smooth ? 'software' : 'software, not smooth'
  }
  const video = document.querySelector('video')
  const quality = video?.getVideoPlaybackQuality()
  const [av1, vp9, avc] = await Promise.all([plays('video/mp4; codecs="av01.0.08M.08"'), plays('video/webm; codecs="vp9"'), plays('video/mp4; codecs="avc1.640028"')])
  return [
    `CapyTube Desktop ${version}`,
    navigator.userAgent,
    `cores ${navigator.hardwareConcurrency}, screen ${screen.width}x${screen.height} at ${devicePixelRatio}`,
    `AV1 ${av1}; VP9 ${vp9}; H.264 ${avc}`,
    `video requests ${pieces.length}: first byte ${middle(pieces.map((p) => p.first))} ms (slowest tenth ${middle(pieces.map((p) => p.first), 0.9)}), ${middle(pieces.filter((p) => p.bytes > 50_000).map((p) => (p.bytes * 8) / p.total / 1000))} Mbit/s`,
    video ? `player ${video.videoWidth}x${video.videoHeight}, ready ${video.readyState}, paused ${video.paused}, dropped ${quality?.droppedVideoFrames}/${quality?.totalVideoFrames}` : 'no player open',
    ...lines.map((l) => `${l.at} ${l.text}${l.times > 1 ? ` (${l.times} times)` : ''}`),
  ].join('\n')
}
