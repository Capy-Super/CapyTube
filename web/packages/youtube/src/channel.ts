import type { ChannelDetails, FeedItem, Page } from '@capytube/core'
import type { YouTube } from './client'
import { collectItems, toItems } from './mappers'
import { field, picture, text } from './nodes'
import { pageOf } from './pages'
import { search } from './feeds'

interface VideosTab {
  videos?: unknown
  playlists?: unknown
  has_continuation?: boolean
  getContinuation(): Promise<VideosTab>
}

function videosPage(tab: VideosTab): Page<FeedItem> {
  // The Playlists tab lists playlists, every other tab videos (or Shorts).
  return pageOf([...toItems(tab.videos), ...toItems(tab.playlists)], tab.has_continuation ? async () => videosPage(await tab.getContinuation()) : undefined)
}

export type ChannelTab = 'videos' | 'shorts' | 'streams' | 'playlists'

interface Tabs {
  has_videos: boolean; has_shorts: boolean; has_live_streams: boolean; has_playlists: boolean
  getVideos(): Promise<unknown>; getShorts(): Promise<unknown>; getLiveStreams(): Promise<unknown>; getPlaylists(): Promise<unknown>
}

/** One tab of a channel, empty when the channel has none. */
export async function channelTab(yt: YouTube, id: string, tab: ChannelTab): Promise<Page<FeedItem>> {
  const page = (await (await yt.innertube()).getChannel(id)) as unknown as Tabs
  const open = {
    videos: page.has_videos && (() => page.getVideos()),
    shorts: page.has_shorts && (() => page.getShorts()),
    streams: page.has_live_streams && (() => page.getLiveStreams()),
    playlists: page.has_playlists && (() => page.getPlaylists()),
  }[tab]
  return open ? videosPage((await open()) as VideosTab) : { items: [] }
}

/** A channel's page: its header (name, picture, banner, @handle, subscribers) and Videos tab. */
export async function channelPage(yt: YouTube, id: string): Promise<ChannelDetails> {
  const page = await (await yt.innertube()).getChannel(id)
  const header = field(page.header, 'content')
  // Rows of the header, e.g. ["@LofiGirl"], ["15.8M subscribers", "500 videos"], in the viewer's language.
  const rows = ((field(header, 'metadata', 'metadata_rows') as unknown[] | undefined) ?? [])
    .map((row) => ((field(row, 'metadata_parts') as unknown[] | undefined) ?? []).map((part) => text(field(part, 'text')) ?? String(field(part, 'text') ?? '')))
  const handle = rows.flat().find((part) => part.startsWith('@'))
  const counts = rows.find((row) => !row.some((part) => part.startsWith('@'))) ?? []
  const metadata = page.metadata as unknown as { title?: string; description?: string; avatar?: { url: string }[] }
  return {
    channel: {
      kind: 'channel',
      id,
      name: metadata.title ?? text(field(header, 'title', 'text')) ?? '',
      avatar: metadata.avatar?.[0]?.url ?? picture(field(header, 'image', 'avatar', 'image')),
      subscribers: counts[0],
    },
    handle,
    description: metadata.description,
    banner: picture(field(header, 'banner', 'image')),
    videoCount: counts[1],
    videos: page.has_videos ? videosPage((await page.getVideos()) as unknown as VideosTab) : { items: [] },
  }
}

/** A topic channel of YouTube's Explore (Music, Gaming, News, Sports, Live): its name and every video on its shelves. */
// When a topic's shelves are empty (Music is, for visitors), videos found by [fallback] stand in.
export async function exploreTopic(yt: YouTube, id: string, fallback: string): Promise<FeedItem[]> {
  const page = (await (await yt.innertube()).getChannel(id)) as unknown as { current_tab?: unknown }
  const items = collectItems(page.current_tab)
  return items.length > 0 ? items : (await search(yt, fallback, 'video')).items
}
