/**
 * SponsorBlock (sponsor.ajay.app): parts of videos that viewers marked as sponsors and the like.
 * Asked by the first four characters of the video id's SHA-256, so the service does not learn
 * which video is being watched. The API allows any origin, so no bridge is needed.
 */
export type SegmentCategory = 'sponsor' | 'selfpromo' | 'interaction' | 'intro' | 'outro' | 'preview' | 'music_offtopic' | 'filler'

export interface Segment {
  category: SegmentCategory
  start: number
  end: number
}

export const SKIPPED_BY_DEFAULT: SegmentCategory[] = ['sponsor', 'selfpromo', 'interaction']

export async function segments(videoId: string, categories: SegmentCategory[] = SKIPPED_BY_DEFAULT): Promise<Segment[]> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(videoId))
  const prefix = [...new Uint8Array(digest)].slice(0, 2).map((b) => b.toString(16).padStart(2, '0')).join('')
  const url = `https://sponsor.ajay.app/api/skipSegments/${prefix}?categories=${encodeURIComponent(JSON.stringify(categories))}`
  const answer = await fetch(url)
  if (answer.status === 404) return []
  if (!answer.ok) throw new Error(`SponsorBlock answered ${answer.status}`)
  const videos = (await answer.json()) as { videoID: string; segments: { category: SegmentCategory; segment: [number, number] }[] }[]
  return (videos.find((v) => v.videoID === videoId)?.segments ?? []).map((s) => ({ category: s.category, start: s.segment[0], end: s.segment[1] }))
}
