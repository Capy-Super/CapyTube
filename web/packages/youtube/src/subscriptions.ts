import type { Video } from '@capytube/core'
import { compact } from '@capytube/core'
import type { YouTube } from './client'

/** A video from a channel's feed, with when it came out, so feeds from many channels can be merged. */
export type FeedVideo = Video & { publishedAt: number }

const decode = (s: string) => s.replace(/&(amp|lt|gt|quot|apos|#39|#(\d+));/g, (_, name: string, code?: string) =>
  code ? String.fromCodePoint(Number(code)) : ({ amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", '#39': "'" } as Record<string, string>)[name] ?? _)

const tag = (xml: string, name: string) => xml.match(new RegExp(`<${name}[^>]*>([\\s\\S]*?)</${name}>`))?.[1]
const attr = (xml: string, name: string, attribute: string) => xml.match(new RegExp(`<${name}[^>]*\\s${attribute}="([^"]*)"`))?.[1]

/** "3 days ago" in [language]. */
export function ago(time: number, language: string, now = Date.now()): string {
  const seconds = (time - now) / 1000
  const format = new Intl.RelativeTimeFormat(language, { numeric: 'auto' })
  for (const [unit, size] of [['year', 31536000], ['month', 2592000], ['week', 604800], ['day', 86400], ['hour', 3600], ['minute', 60]] as const) {
    if (Math.abs(seconds) >= size) return format.format(Math.round(seconds / size), unit)
  }
  return format.format(Math.round(seconds), 'second')
}

/** A channel's public feed (youtube.com/feeds/videos.xml): its latest 15 uploads, no account needed. */
export function parseFeed(xml: string, language: string, now = Date.now()): FeedVideo[] {
  const author = decode(tag(tag(xml, 'author') ?? '', 'name') ?? '')
  return (xml.match(/<entry>[\s\S]*?<\/entry>/g) ?? []).flatMap((entry): FeedVideo[] => {
    const id = tag(entry, 'yt:videoId')
    if (!id) return []
    const publishedAt = Date.parse(tag(entry, 'published') ?? '')
    const views = Number(attr(entry, 'media:statistics', 'views'))
    return [{
      kind: 'video',
      id,
      title: decode(tag(entry, 'title') ?? ''),
      channel: { id: tag(entry, 'yt:channelId'), name: decode(tag(tag(entry, 'author') ?? '', 'name') ?? author) },
      thumbnail: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
      duration: 0,
      views: Number.isFinite(views) && views > 0 ? compact(views, language) : undefined,
      published: Number.isFinite(publishedAt) ? ago(publishedAt, language, now) : undefined,
      isShort: (attr(entry, 'link', 'href') ?? '').includes('/shorts/'),
      publishedAt: Number.isFinite(publishedAt) ? publishedAt : 0,
    }]
  })
}

/**
 * The latest uploads of the given channels, newest first, read from their public feeds as Piped
 * does: subscriptions that work without a Google account. A channel that fails is left out.
 */
export async function latestFrom(yt: YouTube, channelIds: string[], { shorts = false } = {}): Promise<FeedVideo[]> {
  const out: FeedVideo[] = []
  const queue = [...channelIds]
  // A few at a time, so a long list does not flood YouTube.
  await Promise.all(Array.from({ length: Math.min(6, queue.length) }, async () => {
    for (let id = queue.shift(); id; id = queue.shift()) {
      try {
        const answer = await yt.transport.fetch(`https://www.youtube.com/feeds/videos.xml?channel_id=${encodeURIComponent(id)}`)
        if (answer.ok) out.push(...parseFeed(await answer.text(), yt.language))
      } catch {
        // One channel's feed failing should not empty the whole list.
      }
    }
  }))
  return out.filter((v) => shorts || !v.isShort).sort((a, b) => b.publishedAt - a.publishedAt)
}
