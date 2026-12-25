import type { FeedItem, Page, PlaylistDetails } from '@capytube/core'
import type { YouTube } from './client'
import { toItems } from './mappers'
import { picture, text } from './nodes'
import { pageOf } from './pages'

interface Source {
  info: { title?: string; description?: string; author?: { id?: string; name?: string }; thumbnails?: unknown; total_items?: string; views?: string; last_updated?: string }
  items: unknown[]
  has_continuation: boolean
  getContinuation(): Promise<Source>
}

function videosPage(source: Source): Page<FeedItem> {
  return pageOf(toItems(source.items), source.has_continuation ? async () => videosPage(await source.getContinuation()) : undefined)
}

const WATCH_LATER = 'WL'

/** Puts a video in the signed-in account's Watch later on YouTube, or takes it out. Fails when YouTube refuses. */
export async function setWatchLater(yt: YouTube, videoId: string, saved: boolean): Promise<void> {
  const { data } = await (await yt.innertube()).actions.execute('browse/edit_playlist', {
    playlistId: WATCH_LATER,
    actions: [saved ? { action: 'ACTION_ADD_VIDEO', addedVideoId: videoId } : { action: 'ACTION_REMOVE_VIDEO_BY_VIDEO_ID', removedVideoId: videoId }],
  })
  const { status } = data as { status?: string }
  if (status !== 'STATUS_SUCCEEDED') throw new Error(`Watch later: ${status ?? 'no answer'}`)
}

/**
 * The videos in the account's Watch later, by id.
 * ponytail: its first page only (100); older ones show as not saved. Read on when that bothers someone.
 */
export async function watchLaterIds(yt: YouTube): Promise<string[]> {
  return (await playlistPage(yt, WATCH_LATER)).videos.items.map((item) => item.id)
}

/** A playlist's page: title, owner, counts and its videos in order. Mixes are not read here (see details()). */
export async function playlistPage(yt: YouTube, id: string): Promise<PlaylistDetails> {
  const source = (await (await yt.innertube()).getPlaylist(id)) as unknown as Source
  const info = source.info
  return {
    playlist: {
      kind: 'playlist', id,
      title: info.title ?? '',
      thumbnail: picture(info.thumbnails),
      channel: info.author ? { id: info.author.id, name: info.author.name ?? '' } : undefined,
      count: text(info.total_items),
    },
    description: info.description,
    views: text(info.views),
    updated: text(info.last_updated),
    videos: videosPage(source),
  }
}
