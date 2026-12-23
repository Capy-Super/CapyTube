import { mixSeed, seconds, type Channel, type FeedItem, type Playlist, type Video } from '@capytube/core'
import { field, find, isNode, picture, text, type Node } from './nodes'

/** Wide enough for a card on a sharp screen; larger ones only cost time and memory. */
const CARD = 480

const channelId = (node: unknown) => find(node, 'browse_id', (v) => typeof v === 'string' && v.startsWith('UC')) as string | undefined
  ?? find(node, 'browseId', (v) => typeof v === 'string' && v.startsWith('UC')) as string | undefined

const thumbnailOf = (id: string) => `https://i.ytimg.com/vi/${id}/hqdefault.jpg`

/** Any node a list may hold, as something CapyTube shows; undefined for ads, shelves' chrome, etc. */
export function toItem(node: unknown): FeedItem | undefined {
  if (!isNode(node)) return undefined
  switch (node.type) {
    case 'RichItem':
      return toItem(node.content)
    case 'PlaylistPanelVideoWrapper':
      return toItem(node.primary)
    case 'Video':
    case 'CompactVideo':
    case 'GridVideo':
    case 'PlaylistVideo':
    case 'PlaylistPanelVideo':
      return video(node)
    case 'LockupView':
      return lockup(node)
    case 'ShortsLockupView':
    case 'ReelItem':
      return short(node)
    case 'Channel':
    case 'GridChannel':
      return channel(node)
    case 'Playlist':
    case 'GridPlaylist':
    case 'CompactPlaylist':
      return playlist(node)
    default:
      return undefined
  }
}

/** Every item below [nodes], shelves opened up. */
export function toItems(nodes: unknown): FeedItem[] {
  if (!Array.isArray(nodes)) return []
  const out: FeedItem[] = []
  for (const node of nodes) {
    const item = toItem(node)
    if (item) out.push(item)
    else if (isNode(node)) out.push(...toItems(field(node, 'contents') ?? field(node, 'content', 'items') ?? field(node, 'items')))
  }
  return out
}

function video(node: Node): Video | undefined {
  const id = (node.video_id ?? node.id) as string | undefined
  if (!id) return undefined
  // A Mix or playlist panel names its owner with a plain string.
  const author = (typeof node.author === 'string' ? { name: node.author } : node.author) as Node | undefined
  const length = text(node.length_text) ?? text(node.duration)
  const badges = JSON.stringify(node.badges ?? '')
  return {
    kind: 'video',
    id,
    title: text(node.title) ?? '',
    channel: { id: (author?.id as string | undefined) ?? channelId(node), name: (author?.name as string | undefined) ?? text(node.short_byline_text) ?? '', avatar: picture(author?.thumbnails) },
    thumbnail: picture(node.thumbnails, CARD) ?? picture(node.thumbnail, CARD) ?? thumbnailOf(id),
    duration: seconds(length),
    views: text(node.short_view_count) ?? text(node.view_count),
    published: text(node.published),
    isLive: badges.includes('LIVE') || length === undefined && /watching/i.test(text(node.view_count) ?? ''),
  }
}

function lockup(node: Node): FeedItem | undefined {
  const id = node.content_id as string | undefined
  if (!id) return undefined
  const rows = (field(node, 'metadata', 'metadata', 'metadata_rows') as Node[] | undefined) ?? []
  const parts = rows.map((row) => ((row.metadata_parts as Node[] | undefined) ?? []).map((part) => text(part.text) ?? ''))
  const badge = find(node.content_image, 'text', (v) => typeof v === 'string' && /^\d+(:\d{2})+$/.test(v)) as string | undefined
  const title = text(field(node, 'metadata', 'title')) ?? ''
  const faces = field(node, 'metadata', 'image')
  const [avatar, partner] = Array.isArray(field(faces, 'avatars')) ? (field(faces, 'avatars') as unknown[]).map((face) => picture(field(face, 'image'))) : [picture(field(faces, 'avatar', 'image'))]
  const image = picture(field(node, 'content_image', 'image'), CARD) ?? picture(field(node, 'content_image', 'primary_thumbnail', 'image'), CARD)
  // Two rows, [owner] and [views, date], or all in one: [owner, views, date], and [owner, "and another", views, date]
  // for a video made together. A channel's own tabs show no faces and only [views, date].
  const owners = parts.length !== 1 ? parts[0]?.length ?? 0 : !faces ? 0 : partner ? 2 : 1
  const stats = parts.length === 1 ? parts[0]!.slice(owners) : parts[1]
  const ownerName = parts[0]?.slice(0, parts.length === 1 ? owners : 1).join(' ') ?? ''
  const verified = ['CHECK_CIRCLE_FILLED', 'AUDIO_BADGE'].includes(String(field(rows, 0, 'metadata_parts', 0, 'icon'))) || undefined
  switch (node.content_type) {
    case 'VIDEO':
      return {
        kind: 'video', id, title,
        channel: { id: channelId(node.metadata), name: ownerName, avatar, partner, verified },
        thumbnail: image ?? thumbnailOf(id),
        duration: seconds(badge),
        views: stats?.[0], published: stats?.[1],
        isLive: JSON.stringify(node.content_image ?? '').includes('LIVE'),
      }
    case 'PLAYLIST':
    case 'PODCAST':
      return { kind: 'playlist', id, title, thumbnail: image, // A Mix names its artists beside the word "Playlist".
        channel: { name: ownerName || (mixSeed(id) ? parts[0]?.join(' · ') ?? '' : '') }, count: find(node.content_image, 'text') as string | undefined, seed: mixSeed(id) }
    default:
      return undefined
  }
}

function short(node: Node): Video | undefined {
  const id = (node.video_id ?? find(node, 'videoId') ?? find(node, 'video_id')) as string | undefined
  if (!id || typeof id !== 'string') return undefined
  return {
    kind: 'video', id, isShort: true,
    title: text(field(node, 'overlay_metadata', 'primary_text')) ?? text(node.title) ?? text(node.accessibility_text) ?? '',
    channel: { name: '' },
    thumbnail: picture(field(node, 'thumbnail_view_model', 'image'), 360) ?? picture(node.thumbnail, CARD) ?? picture(field(node, 'thumbnail', 'sources'), CARD) ?? thumbnailOf(id),
    duration: 0,
    views: text(field(node, 'overlay_metadata', 'secondary_text')) ?? text(node.views),
  }
}

function channel(node: Node): Channel | undefined {
  const id = (node.id ?? node.author_id ?? channelId(node)) as string | undefined
  if (!id) return undefined
  const author = node.author as Node | undefined
  return {
    kind: 'channel', id,
    name: (author?.name as string | undefined) ?? text(node.title) ?? '',
    avatar: picture(author?.thumbnails ?? node.thumbnails),
    subscribers: text(node.subscriber_count) ?? text(node.subscribers) ?? text(node.video_count),
  }
}

function playlist(node: Node): Playlist | undefined {
  const id = node.id as string | undefined
  if (!id) return undefined
  const author = node.author as Node | undefined
  return {
    kind: 'playlist', id,
    title: text(node.title) ?? '',
    thumbnail: picture(node.thumbnails, CARD) ?? picture(field(node, 'thumbnail_renderer', 'thumbnail')),
    channel: author ? { id: author.id as string | undefined, name: (author.name as string | undefined) ?? '' } : undefined,
    count: text(node.video_count) ?? text(node.video_count_short),
    seed: mixSeed(id),
  }
}

/**
 * Every item anywhere below [root], however deep YouTube nests its shelves (topic channels such as
 * Music or Gaming have no Videos tab, only shelves on their Home tab).
 */
export function collectItems(root: unknown): FeedItem[] {
  const out: FeedItem[] = []
  const walk = (node: unknown, depth: number) => {
    if (!isNode(node) || depth > 14) return
    if (Array.isArray(node)) return node.forEach((n) => walk(n, depth + 1))
    const item = toItem(node)
    if (item) return void out.push(item)
    for (const [key, value] of Object.entries(node)) if (key !== 'endpoint' && key !== 'menu') walk(value, depth + 1)
  }
  walk(root, 0)
  return out
}
