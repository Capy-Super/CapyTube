import type { Comment, Page, Rating } from '@capytube/core'
import type { YouTube } from './client'
import { field, find, picture, text } from './nodes'
import { pageOf } from './pages'

export type CommentSort = 'top' | 'newest'

/** A way YouTube hands over with a comment, for the account it answered: to rate it, to answer it. */
interface Way { call(actions: unknown, args?: object): Promise<{ data?: unknown }> }

interface Ways { like_command?: Way; dislike_command?: Way; unlike_command?: Way; undislike_command?: Way; write?: Way }

/** By comment id, and by video id for a comment of one's own. */
const ways = new Map<string, Ways>()
function remember(id: string, way: Ways) {
  ways.delete(id)
  ways.set(id, way)
  // The oldest go: nobody has thousands of comments on screen.
  if (ways.size > 3000) ways.delete(ways.keys().next().value!)
}

interface Thread {
  comment: (Ways & {
    reply_command?: unknown
    comment_id: string
    content?: unknown
    published_time?: string
    like_count?: string
    like_count_liked?: string
    is_liked?: boolean
    is_disliked?: boolean
    reply_count?: string
    is_pinned?: boolean
    is_hearted?: boolean
    author_is_channel_owner?: boolean
    author?: { id?: string; name?: string; thumbnails?: unknown }
  }) | null
  has_replies: boolean
  replies?: Thread[]
  getReplies(): Promise<Thread>
}

interface Comments {
  contents: Thread[]
  header?: { count?: unknown; comments_count?: unknown; create_renderer?: unknown }
  has_continuation: boolean
  getContinuation(): Promise<Comments>
}

function toComment(thread: Thread): Comment | undefined {
  const c = thread.comment
  if (!c) return undefined
  const { like_command, dislike_command, unlike_command, undislike_command } = c
  if (like_command) remember(c.comment_id, { like_command, dislike_command, unlike_command, undislike_command, write: field(c.reply_command, 'dialog', 'reply_button', 'endpoint') as Way | undefined })
  return {
    id: c.comment_id,
    author: { id: c.author?.id, name: c.author?.name ?? '', avatar: picture(c.author?.thumbnails) },
    text: text(c.content) ?? '',
    published: c.published_time,
    likes: c.like_count && c.like_count !== '0' ? c.like_count : undefined,
    likesWithMine: c.like_count_liked,
    rating: c.is_liked ? 'like' : c.is_disliked ? 'dislike' : undefined,
    open: Boolean(like_command),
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

/** A video's comments, top or newest first, with how many there are ("1.2K") and whether the account may write one. */
export async function comments(yt: YouTube, videoId: string, sort: CommentSort = 'top'): Promise<Page<Comment> & { count?: string; canWrite: boolean }> {
  const tube = await yt.innertube()
  const source = (await tube.getComments(videoId, sort === 'top' ? 'TOP_COMMENTS' : 'NEWEST_FIRST')) as unknown as Comments
  const write = tube.session.logged_in ? (field(source.header?.create_renderer, 'submit_button', 'endpoint') as Way | undefined) : undefined
  if (write) remember(videoId, { write })
  return { ...commentsPage(source), count: text(source.header?.comments_count) ?? text(source.header?.count), canWrite: Boolean(write) }
}

async function go(yt: YouTube, way: Way | undefined, args?: object) {
  if (!way) throw new Error('YouTube gave no way to do this')
  const { data } = await way.call((await yt.innertube()).actions, args)
  // YouTube can answer 200 and still refuse.
  const status = find(data, 'status', (value) => typeof value === 'string' && value.startsWith('STATUS_'))
  if (status !== undefined && status !== 'STATUS_SUCCEEDED') throw new Error(String(status))
}

/** Likes or dislikes a comment for the signed-in account, or takes back what it said before ([was]). Fails when YouTube refuses. */
export function rateComment(yt: YouTube, id: string, rating: Rating | undefined, was: Rating | undefined): Promise<void> {
  const way = ways.get(id)
  return go(yt, rating === 'like' ? way?.like_command : rating === 'dislike' ? way?.dislike_command : was === 'like' ? way?.unlike_command : way?.undislike_command)
}

/** Posts a comment on a video, or an answer to a comment ([under]: its id), as the signed-in account. Fails when YouTube refuses. */
export function writeComment(yt: YouTube, under: string, words: string): Promise<void> {
  return go(yt, ways.get(under)?.write, { commentText: words })
}
