import { YTNodes } from 'youtubei.js/web'
import { seconds, type Rating, type Storyboard, type Chapter, type Queue, type Video, type VideoDetails } from '@capytube/core'
import type { YouTube } from './client'
import { toItems } from './mappers'
import { field, find, isNode, picture, text } from './nodes'

/**
 * Everything the watch page shows about a video, in one call. Played from a list ([list]: a
 * playlist or a Mix), YouTube's "next" answer also carries the list, read into [VideoDetails.queue].
 */
export async function details(yt: YouTube, videoId: string, list?: string): Promise<VideoDetails> {
  const tube = await yt.innertube()
  const info = list ? await tube.getInfo(new YTNodes.NavigationEndpoint({ watchEndpoint: { videoId, playlistId: list } })) : await tube.getInfo(videoId)
  const basic = info.basic_info
  const owner = field(info.secondary_info, 'owner', 'author')
  return {
    video: {
      kind: 'video',
      id: videoId,
      title: text(field(info.primary_info, 'title')) ?? basic.title ?? '',
      channel: {
        id: (field(owner, 'id') as string | undefined) ?? basic.channel_id,
        name: (field(owner, 'name') as string | undefined) ?? basic.author ?? '',
        avatar: picture(field(owner, 'thumbnails')),
      },
      thumbnail: picture(basic.thumbnail) ?? `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
      // A live stream's "duration" is how long it has run; it has no length to show.
      duration: basic.is_live || basic.is_post_live_dvr ? 0 : basic.duration ?? 0,
      views: text(field(info.primary_info, 'short_view_count')) ?? text(field(info.primary_info, 'view_count', 'view_count')),
      published: text(field(info.primary_info, 'relative_date')) ?? text(field(info.primary_info, 'published')),
      isLive: Boolean(basic.is_live),
    },
    description: text(field(info.secondary_info, 'description')) ?? basic.short_description ?? '',
    likes: basic.like_count !== undefined ? String(basic.like_count) : undefined,
    rating: basic.is_liked ? 'like' : basic.is_disliked ? 'dislike' : undefined,
    subscribers: text(field(info.secondary_info, 'owner', 'subscriber_count')),
    chapters: chapters(info.player_overlays),
    related: toItems(info.watch_next_feed),
    queue: queueOf(info.playlist),
    autoplay: info.autoplay_video_endpoint?.payload?.videoId as string | undefined,
    storyboard: storyboard(info.storyboards),
  }
}

/** Likes or dislikes a video for the signed-in account, or takes that back. Fails when YouTube refuses. */
export async function rateVideo(yt: YouTube, videoId: string, rating: Rating | undefined): Promise<void> {
  await (await yt.innertube()).actions.execute(`like/${rating ?? 'removelike'}`, { target: { videoId } })
}

function queueOf(playlist: unknown): Queue | undefined {
  if (!isNode(playlist) || typeof playlist.id !== 'string') return undefined
  const videos = toItems(playlist.contents).filter((item): item is Video => item.kind === 'video')
  return {
    id: playlist.id,
    title: text(playlist.title) ?? '',
    author: text(playlist.author) ?? text(field(playlist, 'author', 'name')),
    videos,
    index: Number(playlist.current_index ?? 0),
  }
}

/** The sharpest set of seek pictures (live streams have none that fit). */
function storyboard(node: unknown): Storyboard | undefined {
  const boards = field(node, 'boards')
  const best: unknown = Array.isArray(boards) ? boards.at(-1) : undefined
  const read = (key: string) => Number(field(best, key))
  const url = field(best, 'template_url')
  const board = { url: String(url), width: read('thumbnail_width'), height: read('thumbnail_height'), count: read('thumbnail_count'), every: read('interval') / 1000, columns: read('columns'), rows: read('rows') }
  return typeof url === 'string' && [board.width, board.height, board.count, board.every, board.columns, board.rows].every((n) => n > 0) ? board : undefined
}

/** Chapters from the player bar, when the video has them. */
function chapters(overlays: unknown): Chapter[] {
  const markers = find(overlays, 'chapters', Array.isArray) as unknown[] | undefined
  return (markers ?? []).filter(isNode).map((chapter) => ({
    title: text(chapter.title) ?? '',
    start: Number(chapter.time_range_start_millis ?? 0) / 1000 || seconds(text(chapter.time_description)),
    thumbnail: picture(chapter.thumbnail),
  }))
}
