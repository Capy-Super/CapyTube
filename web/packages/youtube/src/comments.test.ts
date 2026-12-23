import { expect, it } from 'vitest'
import type { YouTube } from './client'
import { comments, rateComment, writeComment } from './comments'
import { rateVideo } from './watch'

it('rates, writes and answers with the ways YouTube gave, and passes on a refusal', async () => {
  const sent: unknown[] = []
  let status = 'STATUS_SUCCEEDED'
  const way = (name: string) => ({ call: async (_: unknown, args?: { commentText?: string }) => { sent.push([name, args?.commentText].filter(Boolean).join(': ')); return { data: { actions: [{ createCommentAction: { actionResult: { status } } }] } } } })
  const comment = { comment_id: 'c1', like_count: '57', like_count_liked: '58', is_liked: true, like_command: way('like'), dislike_command: way('dislike'), unlike_command: way('unlike'), undislike_command: way('undislike'), reply_command: { dialog: { reply_button: { endpoint: way('answer') } } } }
  const source = { contents: [{ comment, has_replies: false }], header: { create_renderer: { submit_button: { endpoint: way('write') } } }, has_continuation: false }
  const tube = { session: { logged_in: true }, getComments: async () => source, actions: { execute: async (path: string, args: object) => { sent.push([path, args]) } } }
  const yt = { innertube: async () => tube } as unknown as YouTube

  const page = await comments(yt, 'v1')
  expect(page).toMatchObject({ canWrite: true, items: [{ id: 'c1', likes: '57', likesWithMine: '58', rating: 'like', open: true }] })
  await rateComment(yt, 'c1', undefined, 'like')
  await rateComment(yt, 'c1', 'dislike', undefined)
  await rateComment(yt, 'c1', undefined, 'dislike')
  await rateComment(yt, 'c1', 'like', undefined)
  await writeComment(yt, 'v1', 'hello')
  await writeComment(yt, 'c1', 'hi')
  expect(sent).toEqual(['unlike', 'dislike', 'undislike', 'like', 'write: hello', 'answer: hi'])

  status = 'STATUS_FAILED'
  await expect(writeComment(yt, 'v1', 'again')).rejects.toThrow('STATUS_FAILED')
  await expect(rateComment(yt, 'unknown', 'like', undefined)).rejects.toThrow()

  sent.length = 0
  await rateVideo(yt, 'v1', 'like')
  await rateVideo(yt, 'v1', undefined)
  expect(sent).toEqual([['like/like', { target: { videoId: 'v1' } }], ['like/removelike', { target: { videoId: 'v1' } }]])

  tube.session.logged_in = false
  expect((await comments(yt, 'v1')).canWrite).toBe(false)
})
