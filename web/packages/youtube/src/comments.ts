import type { Comment, Page } from '@capytube/core'
import type { YouTube } from './client'
import { picture, text } from './nodes'
import { pageOf } from './pages'

export type CommentSort = 'top' | 'newest'

interface Thread {
  comment: {
    comment_id: string
    content?: unknown
    published_time?: string
    like_count?: string
    reply_count?: string
    is_pinned?: boolean
    is_hearted?: boolean
    author_is_channel_owner?: boolean
    author?: { id?: string; name?: string; thumbnails?: unknown }
  } | null
  has_replies: boolean
  replies?: Thread[]
  getReplies(): Promise<Thread>
}

interface Comments {
  contents: Thread[]
  header?: { count?: unknown; comments_count?: unknown }
  has_continuation: boolean
  getContinuation(): Promise<Comments>
}

function toComment(thread: Thread): Comment | undefined {
  const c = thread.comment
  if (!c) return undefined
  return {
    id: c.comment_id,
    author: { id: c.author?.id, name: c.author?.name ?? '', avatar: picture(c.author?.thumbnails) },
    text: text(c.content) ?? '',
    published: c.published_time,
    likes: c.like_count && c.like_count !== '0' ? c.like_count : undefined,
    pinned: c.is_pinned,
    byOwner: c.author_is_channel_owner,
    hearted: c.is_hearted,
    replyCount: c.reply_count && c.reply_count !== '0' ? c.reply_count : undefined,
    // ponytail: first batch of replies only (about ten); add thread.getContinuation() if long threads matter.
    replies: thread.has_replies ? pageOf<Comment>([], async () => ({ items: list((await thread.getReplies()).replies) })).next : undefined,
  }
}

const list = (threads: Thread[] | undefined) => (threads ?? []).flatMap((t) => toComment(t) ?? [])

function commentsPage(source: Comments): Page<Comment> {
  return pageOf(list(source.contents), source.has_continuation ? async () => commentsPage(await source.getContinuation()) : undefined)
}

/** A video's comments, top or newest first, with how many there are ("1.2K"). */
export async function comments(yt: YouTube, videoId: string, sort: CommentSort = 'top'): Promise<Page<Comment> & { count?: string }> {
  const source = (await (await yt.innertube()).getComments(videoId, sort === 'top' ? 'TOP_COMMENTS' : 'NEWEST_FIRST')) as unknown as Comments
  return { ...commentsPage(source), count: text(source.header?.comments_count) ?? text(source.header?.count) }
}
