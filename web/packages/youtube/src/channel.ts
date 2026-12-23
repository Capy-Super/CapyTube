import type { ChannelAbout, ChannelDetails, ChannelTab, FeedItem, Page, Post, Shelf, Video } from '@capytube/core'
import type { YouTube } from './client'
import { collectItems, toItem, toItems } from './mappers'
import { field, find, isNode, picture, text, type Node } from './nodes'
import { pageOf } from './pages'
import { search } from './feeds'

interface VideosTab {
  videos?: unknown
  playlists?: unknown
  posts?: unknown
  has_continuation?: boolean
  getContinuation(): Promise<VideosTab>
}

function videosPage(tab: VideosTab): Page<FeedItem> {
  // The Playlists, Podcasts and Releases tabs list playlists, every other tab videos (or Shorts).
  return pageOf([...toItems(tab.videos), ...toItems(tab.playlists)], tab.has_continuation ? async () => videosPage(await tab.getContinuation()) : undefined)
}

type ListTab = Exclude<ChannelTab, 'home' | 'posts'>

/** youtubei.js's words for each tab, in YouTube's order: whether the channel has it, and how to open it. */
const TABS: Record<ChannelTab, [has: string, open: string]> = {
  home: ['has_home', 'getHome'],
  videos: ['has_videos', 'getVideos'],
  shorts: ['has_shorts', 'getShorts'],
  streams: ['has_live_streams', 'getLiveStreams'],
  releases: ['has_releases', 'getReleases'],
  podcasts: ['has_podcasts', 'getPodcasts'],
  playlists: ['has_playlists', 'getPlaylists'],
  posts: ['has_community', 'getCommunity'],
}

async function openTab(yt: YouTube, id: string, tab: ChannelTab): Promise<VideosTab | undefined> {
  const page = (await (await yt.innertube()).getChannel(id)) as unknown as Record<string, unknown>
  const [has, open] = TABS[tab]
  return page[has] ? (page[open] as () => Promise<VideosTab>).call(page) : undefined
}

/** One tab of a channel, empty when the channel has none. */
export async function channelTab(yt: YouTube, id: string, tab: ListTab): Promise<Page<FeedItem>> {
  const found = await openTab(yt, id, tab)
  return found ? videosPage(found) : { items: [] }
}

/** The channel's own videos that match [query]. */
export async function channelSearch(yt: YouTube, id: string, query: string): Promise<Page<FeedItem>> {
  return videosPage((await (await (await yt.innertube()).getChannel(id)).search(query)) as unknown as VideosTab)
}

/** The channel's posts, newest first. */
export async function channelPosts(yt: YouTube, id: string): Promise<Page<Post>> {
  const postsPage = (tab: VideosTab): Page<Post> =>
    pageOf([...((tab.posts as Iterable<unknown> | undefined) ?? [])].flatMap((node) => toPost(node) ?? []), tab.has_continuation ? async () => postsPage(await tab.getContinuation()) : undefined)
  const found = await openTab(yt, id, 'posts')
  return found ? postsPage(found) : { items: [] }
}

export function toPost(node: unknown): Post | undefined {
  const id = field(node, 'id')
  if (typeof id !== 'string') return undefined
  // A post shared from another channel shows that one's pictures.
  const shown = field(node, 'attachment') ?? field(node, 'original_post', 'attachment')
  const images = field(shown, 'type') === 'PostMultiImage' ? field(shown, 'images') : [shown]
  const choices = field(shown, 'choices')
  const reply = field(node, 'action_buttons', 'reply_button') as Node | undefined
  return {
    id,
    text: text(field(node, 'content')) ?? text(field(node, 'original_post', 'content')) ?? '',
    published: text(field(node, 'published')),
    likes: text(field(node, 'vote_count')),
    // With an account the count is only in the button's label: "1.8K comments", "1,8 N bình luận".
    comments: text(reply?.text) ?? text(reply?.label)?.match(/\d[\d.,]*(?:\s?(?:K|M|B|N|Tr|T)(?!\p{L}))?/u)?.[0],
    images: (Array.isArray(images) ? images : []).flatMap((image) => picture(field(image, 'image')) ?? []),
    item: toItem(shown),
    poll: Array.isArray(choices) ? { choices: choices.flatMap((choice) => text(field(choice, 'text')) ?? []), votes: text(field(shown, 'total_votes')) } : undefined,
  }
}

/** What the channel says about itself: the whole description, its links, when it began. */
export async function channelAbout(yt: YouTube, id: string): Promise<ChannelAbout> {
  const about = await (await (await yt.innertube()).getChannel(id)).getAbout()
  const info = field(about, 'metadata') ?? about
  const links = field(info, 'links')
  return {
    description: text(field(info, 'description')),
    links: (Array.isArray(links) ? links : []).flatMap((link) => {
      const url = outside(find(field(link, 'link'), 'url', (v) => typeof v === 'string') ?? `https://${text(field(link, 'link'))}`)
      return url ? [{ title: text(field(link, 'title')) ?? url, url }] : []
    }),
    facts: ['joined_date', 'view_count', 'country'].flatMap((key) => text(field(info, key)) ?? []),
  }
}

/** The address behind YouTube's "you are leaving" page; undefined for anything but a web address. */
export function outside(url: unknown): string | undefined {
  try {
    const at = new URL(String(url))
    const to = at.pathname === '/redirect' && /(^|\.)youtube\.com$/.test(at.hostname) ? new URL(at.searchParams.get('q') ?? '') : at
    return /^https?:$/.test(to.protocol) ? to.href : undefined
  } catch {
    return undefined
  }
}

/**
 * Handle, subscribers and videos from the header, in the viewer's language. YouTube writes them as
 * parts of a row, or the two counts as one text ("270K1.6K") with a little picture between them.
 */
export function headerFacts(rows: unknown): { handle?: string; subscribers?: string; videoCount?: string } {
  const parts = (Array.isArray(rows) ? rows : []).flatMap((row) => (field(row, 'metadata_parts') as unknown[] | undefined) ?? []).flatMap((part) => {
    const whole = text(field(part, 'text'))
    const cut = Number(find(field(part, 'text', 'runs'), 'startIndex') ?? 0)
    return !whole ? [] : cut > 0 && cut < whole.length ? [whole.slice(0, cut), whole.slice(cut)] : [whole]
  })
  const [subscribers, videoCount] = parts.filter((part) => !part.startsWith('@'))
  return { handle: parts.find((part) => part.startsWith('@')), subscribers, videoCount }
}

/** A channel's page: its header (name, picture, banner, @handle, counts), its tabs and its Home. */
export async function channelPage(yt: YouTube, id: string): Promise<ChannelDetails> {
  const page = await (await yt.innertube()).getChannel(id)
  const header = field(page.header, 'content')
  const { handle, subscribers, videoCount } = headerFacts(field(header, 'metadata', 'metadata_rows'))
  const metadata = page.metadata as unknown as { title?: string; description?: string; avatar?: { url: string }[] }
  const name = metadata.title ?? text(field(header, 'title', 'text')) ?? ''
  // The page opens on Home: its rows came along.
  const rows = ((field(page, 'current_tab', 'content', 'contents') as unknown[] | undefined) ?? []).flatMap((s) => (field(s, 'contents') as unknown[] | undefined) ?? [s])
  const shelves = rows.flatMap((row) => toShelf(row) ?? [])
  const has = page as unknown as Record<string, unknown>
  const own = (item: FeedItem): FeedItem => (item.kind === 'video' && !item.channel.id ? { ...item, channel: { ...item.channel, id } } : item)
  const featured = featuredVideo(rows, { id, name })
  return {
    channel: { kind: 'channel', id, name, avatar: metadata.avatar?.[0]?.url ?? picture(field(header, 'image', 'avatar', 'image')), subscribers },
    handle,
    description: metadata.description,
    banner: picture(field(header, 'banner', 'image')),
    videoCount,
    // The tick (or an artist's note) is a picture at the end of the name.
    verified: ['CHECK_CIRCLE_FILLED', 'AUDIO_BADGE'].includes(String(find(field(header, 'title'), 'imageName'))),
    tabs: (Object.keys(TABS) as ChannelTab[]).filter((tab) => (tab === 'home' ? shelves.length > 0 || featured : has[TABS[tab][0]])),
    canSearch: page.has_search,
    featured,
    shelves: shelves.map((shelf) => ({ ...shelf, items: shelf.items.map(own) })),
  }
}

function featuredVideo(rows: unknown[], channel: { id: string; name: string }): Video | undefined {
  const node = rows.find((row) => field(row, 'type') === 'ChannelVideoPlayer')
  const id = field(node, 'id')
  if (typeof id !== 'string') return toItems(field(rows.find((row) => field(row, 'type') === 'ChannelFeaturedContent'), 'items')).find((item) => item.kind === 'video')
  return { kind: 'video', id, title: text(field(node, 'title')) ?? '', channel, thumbnail: `https://i.ytimg.com/vi/${id}/hqdefault.jpg`, duration: 0, views: text(field(node, 'view_count')), published: text(field(node, 'published_time')) }
}

function toShelf(row: unknown): Shelf | undefined {
  if (!isNode(row) || !['Shelf', 'ReelShelf'].includes(String(row.type))) return undefined
  const items = toItems(field(row, 'content', 'items') ?? row.items)
  if (items.length === 0) return undefined
  const to = field(row, 'endpoint', 'payload', 'browseId')
  const list = typeof to === 'string' && to.startsWith('VL') ? to.slice(2) : undefined
  return { title: text(row.title) ?? '', items, list, tab: list ? undefined : row.type === 'ReelShelf' ? 'shorts' : tabOf(field(row, 'endpoint', 'payload', 'params')) }
}

/** The tab an address leads to: its name stands in YouTube's packed parameters. */
function tabOf(params: unknown): ChannelTab | undefined {
  if (typeof params !== 'string') return undefined
  try {
    const packed = atob(decodeURIComponent(params))
    return (['videos', 'shorts', 'streams', 'releases', 'podcasts', 'playlists', 'posts'] as const).find((tab) => packed.slice(2).startsWith(tab))
  } catch {
    return undefined
  }
}

/** A topic channel of YouTube's Explore (Music, Gaming, News, Sports, Live): its name and every video on its shelves. */
// When a topic's shelves are empty (Music is, for visitors), videos found by [fallback] stand in.
export async function exploreTopic(yt: YouTube, id: string, fallback: string): Promise<FeedItem[]> {
  const page = (await (await yt.innertube()).getChannel(id)) as unknown as { current_tab?: unknown }
  const items = collectItems(page.current_tab)
  return items.length > 0 ? items : (await search(yt, fallback, 'video')).items
}
