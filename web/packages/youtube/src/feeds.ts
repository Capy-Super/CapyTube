import { YT, type Innertube } from 'youtubei.js/web'
import type { FeedItem, GuideChannel, HomePage, Page, Profile } from '@capytube/core'
import { field, find, isNode, picture, text } from './nodes'
import type { YouTube } from './client'
import { toItem, toItems } from './mappers'
import { nextPage, pageOf } from './pages'

interface Continuable {
  has_continuation?: boolean
  getContinuation(): Promise<Continuable>
}

function paged(source: Continuable, items: (source: Continuable) => unknown): Page<FeedItem> {
  const found = toItems(items(source))
  return pageOf(found, source.has_continuation ? async () => paged(await source.getContinuation(), items) : undefined)
}

interface HomeFeed extends Continuable {
  filter_nodes?: { primary_filters?: Iterable<unknown> }
  applyFilter(topic: string): Promise<HomeFeed>
}

/** The Home each session opened last: its topics lead on from there. */
const opened = new WeakMap<object, HomeFeed>()

/** The topics above Home, "All" first; what stands before it (making a feed with AI) is not a topic. */
function topicsOf(feed: HomeFeed | undefined): string[] {
  const chips = [...(feed?.filter_nodes?.primary_filters ?? [])]
  return chips.slice(Math.max(0, chips.findIndex((chip) => field(chip, 'is_selected')))).flatMap((chip) => text(field(chip, 'text')) ?? [])
}

function homePage(feed: HomeFeed, topics: string[] = []): HomePage {
  const grid = field(feed, 'contents')
  const actions = field(feed, 'page', 'on_response_received_actions')
  // A topic and every later page come as changes to the page: the topic's in two parts, chips and list.
  const nodes = field(grid, 'type') === 'RichGrid' || !Array.isArray(actions) ? field(grid, 'contents') : actions.flatMap((action) => field(action, 'contents') ?? [])
  const items: FeedItem[] = []
  const shelves: HomePage['shelves'] = []
  for (const node of Array.isArray(nodes) ? nodes : []) {
    const shelf = field(node, 'content', 'type') === 'RichShelf' ? toItems(field(node, 'content', 'contents')) : []
    if (shelf.length) shelves.push({ at: items.length, title: text(field(node, 'content', 'title')) ?? '', items: shelf })
    // Anything else (advertisements, notices) is not a video.
    else items.push(...[toItem(node)].flatMap((item) => item ?? []))
  }
  return { ...pageOf(items, feed.has_continuation ? async () => homePage((await feed.getContinuation()) as HomeFeed) : undefined), shelves, topics }
}

/**
 * Home as youtube.com itself opens it, for the signed-in account: always with its rows of Shorts,
 * which YouTube's API often leaves out. The API answers when the page cannot be read.
 */
async function openHome(yt: YouTube, tube: Innertube): Promise<HomeFeed> {
  const cookie = tube.session?.logged_in ? await yt.transport.cookie?.() : undefined
  if (cookie) {
    try {
      // persist_hl=0: the account's own language on YouTube stays as it is.
      const page = await yt.transport.fetch(`https://www.youtube.com/?hl=${yt.language}&persist_hl=0`, { headers: { cookie, 'accept-language': yt.language } })
      const data = /ytInitialData\s*=\s*(\{.+?\});<\/script>/s.exec(await page.text())?.[1]
      const feed = data && (new YT.HomeFeed(tube.actions, { success: true, status_code: 200, data: JSON.parse(data) }) as unknown as HomeFeed)
      if (feed && (field(feed, 'contents', 'contents', 'length') as number) > 1) return feed
    } catch { /* The API is asked instead. */ }
  }
  return (await tube.getHomeFeed()) as unknown as HomeFeed
}

/** What Home has shown in each session. */
const shown = new WeakMap<object, Set<string>>()

/**
 * YouTube repeats its answer for a while, so Home opened again would look the same. What was not
 * shown yet comes first, from the pages after it when the first has too little that is new.
 */
async function fresh(session: object, first: HomePage): Promise<HomePage> {
  let seen = shown.get(session) ?? new Set<string>()
  const pages = [first]
  const items = () => pages.flatMap((page) => page.items)
  const unseen = (item: FeedItem) => !seen.has(item.id)
  while (seen.size && pages.length < 4 && pages.at(-1)!.next && items().filter(unseen).length < 12) {
    const more = await nextPage<FeedItem>(pages.at(-1)!.next!).catch(() => undefined)
    if (!more) break
    pages.push(more as HomePage)
  }
  const newFirst = (list: FeedItem[]) => [...list.filter(unseen), ...list.filter((item) => !unseen(item))]
  let before = 0
  const shelves = pages.flatMap((page) => {
    const rows = page.shelves.map((shelf) => ({ ...shelf, at: before + shelf.at, items: newFirst(shelf.items) }))
    before += page.items.length
    return rows
  })
  const list = newFirst(items())
  // Everything was seen: start over.
  if (!list.some(unseen)) seen = new Set()
  shown.set(session, seen)
  const mark = <P extends { items: FeedItem[]; next?: string; shelves: HomePage['shelves'] }>(page: P): P => {
    for (const item of [...page.items, ...page.shelves.flatMap((shelf) => shelf.items)]) seen.add(item.id)
    const { next } = page
    return next ? { ...page, ...pageOf(page.items, async () => mark((await nextPage<FeedItem>(next)) as HomePage)) } : page
  }
  return mark({ ...first, items: list, shelves, next: pages.at(-1)!.next })
}

/**
 * YouTube's own Home, all of it or one [topic]; opened again, it starts with what it has not shown. Empty when nobody is signed in: YouTube asks those
 * visitors to search first.
 */
export async function home(yt: YouTube, topic?: string): Promise<HomePage> {
  const tube = await yt.innertube()
  const known = topic ? opened.get(tube) : undefined
  // The way to a topic grows old with the page it came from; then Home is opened again for it.
  const again = known && topicsOf(known).includes(topic!) ? await known.applyFilter(topic!).catch(() => undefined) : undefined
  if (again) return homePage(again, topicsOf(known))
  const feed = await openHome(yt, tube)
  opened.set(tube, feed)
  const topics = topicsOf(feed)
  return topic && topics.includes(topic) ? homePage(await feed.applyFilter(topic), topics) : fresh(tube, homePage(feed, topics))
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
