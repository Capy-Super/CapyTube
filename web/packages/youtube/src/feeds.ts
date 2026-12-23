import type { FeedItem, GuideChannel, Page, Profile } from '@capytube/core'
import { field, find, isNode, picture, text } from './nodes'
import type { YouTube } from './client'
import { toItems } from './mappers'
import { pageOf } from './pages'

interface Continuable {
  has_continuation?: boolean
  getContinuation(): Promise<Continuable>
}

function paged(source: Continuable, items: (source: Continuable) => unknown): Page<FeedItem> {
  const found = toItems(items(source))
  return pageOf(found, source.has_continuation ? async () => paged(await source.getContinuation(), items) : undefined)
}

/** YouTube's own Home. Empty when nobody is signed in: YouTube asks those visitors to search first. */
export async function home(yt: YouTube): Promise<Page<FeedItem>> {
  const feed = await (await yt.innertube()).getHomeFeed()
  return paged(feed as unknown as Continuable, (f) => (f as unknown as { contents?: { contents?: unknown } }).contents?.contents)
}

export type SearchKind = 'all' | 'video' | 'channel' | 'playlist'

export async function search(yt: YouTube, query: string, kind: SearchKind = 'all'): Promise<Page<FeedItem>> {
  const result = await (await yt.innertube()).search(query, kind === 'all' ? {} : { type: kind })
  return paged(result as unknown as Continuable, (r) => (r as unknown as { results?: unknown }).results)
}

export async function suggestions(yt: YouTube, query: string): Promise<string[]> {
  if (!query.trim()) return []
  return (await yt.innertube()).getSearchSuggestions(query)
}

/** Videos related to one video: how Home is filled for someone who is not signed in. */
export async function related(yt: YouTube, videoId: string): Promise<FeedItem[]> {
  const info = await (await yt.innertube()).getInfo(videoId)
  return toItems(info.watch_next_feed)
}

/** Who is signed in, or null for a visitor. */
export async function profile(yt: YouTube): Promise<Profile | null> {
  const tube = await yt.innertube()
  if (!tube.session.logged_in) return null
  const info = await tube.account.getInfo()
  const name = text(find(info.contents, 'account_name'))
  if (!name) return null
  const handle = text(find(info.contents, 'channel_handle'))
  // The handle leads to the account's own channel id.
  const channelId = handle
    ? await tube.resolveURL(`https://www.youtube.com/${handle}`).then((e) => e.payload?.browseId as string | undefined).catch(() => undefined)
    : undefined
  return { name, handle, photo: picture(find(info.contents, 'account_photo')), channelId }
}

/** The channels in the account's own side list on YouTube, in YouTube's order. */
export async function guideChannels(yt: YouTube): Promise<GuideChannel[]> {
  const guide = await (await yt.innertube()).getGuide()
  const found = new Map<string, GuideChannel>()
  const walk = (node: unknown, depth = 0) => {
    if (!isNode(node) || depth > 10) return
    if (Array.isArray(node)) return node.forEach((n) => walk(n, depth + 1))
    const id = find(node.endpoint, 'browseId') ?? find(node.endpoint, 'browse_id')
    if (node.type === 'GuideEntry' && typeof id === 'string' && id.startsWith('UC') && Array.isArray(node.thumbnails) && node.thumbnails.length) {
      if (!found.has(id)) found.set(id, { id, name: text(node.title) ?? '', avatar: picture(node.thumbnails), fresh: JSON.stringify(node).includes('NEW_CONTENT') })
      return
    }
    for (const value of Object.values(node)) walk(value, depth + 1)
  }
  walk(guide.contents)
  return [...found.values()]
}

/** Every channel the account is subscribed to, by id: the side list above stops at 100. */
export async function subscribedIds(yt: YouTube): Promise<string[]> {
  const ids: string[] = []
  type Channels = Continuable & { channels: Iterable<unknown> }
  let page = (await (await yt.innertube()).getChannelsFeed()) as unknown as Channels
  for (;;) {
    for (const channel of page.channels) {
      const id = field(channel, 'id') ?? field(channel, 'author', 'id')
      if (typeof id === 'string') ids.push(id)
    }
    if (!page.has_continuation) return ids
    page = (await page.getContinuation()) as Channels
  }
}

/** Subscribes the signed-in account to a channel on YouTube, or ends it. Fails when YouTube refuses. */
export async function setSubscribed(yt: YouTube, channelId: string, subscribed: boolean): Promise<void> {
  const { interact } = await yt.innertube()
  await (subscribed ? interact.subscribe(channelId) : interact.unsubscribe(channelId))
}

/** The account's playlists (Watch later and Liked videos among them). */
export async function accountPlaylists(yt: YouTube): Promise<FeedItem[]> {
  const feed = (await (await yt.innertube()).getPlaylists()) as unknown as { playlists?: unknown; page_contents?: unknown }
  return toItems(feed.playlists)
}

const videosOf = (f: Continuable) => (f as unknown as { videos?: unknown }).videos

/** The signed-in account's Subscriptions feed, newest first. */
export async function subscriptionsFeed(yt: YouTube): Promise<Page<FeedItem>> {
  return paged((await (await yt.innertube()).getSubscriptionsFeed()) as unknown as Continuable, videosOf)
}

/** The signed-in account's watch history on YouTube. */
export async function watchHistory(yt: YouTube): Promise<Page<FeedItem>> {
  return paged((await (await yt.innertube()).getHistory()) as unknown as Continuable, videosOf)
}
