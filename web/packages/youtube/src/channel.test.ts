import { expect, it } from 'vitest'
import { headerFacts, outside, toPost } from './channel'

const part = (text: string, startIndex?: number) => ({ text: { text, runs: [{ text, attachment: startIndex === undefined ? undefined : { startIndex } }] } })

it('reads the counts of a channel, joined or apart', () => {
  expect(headerFacts([{ metadata_parts: [part('@Phong'), part('270 N1,6 N', 5)] }])).toEqual({ handle: '@Phong', subscribers: '270 N', videoCount: '1,6 N' })
  expect(headerFacts([{ metadata_parts: [part('@LofiGirl')] }, { metadata_parts: [part('15.8M subscribers'), part('500 videos')] }])).toEqual({ handle: '@LofiGirl', subscribers: '15.8M subscribers', videoCount: '500 videos' })
  expect(headerFacts(undefined)).toEqual({ handle: undefined, subscribers: undefined, videoCount: undefined })
})

it('opens the real address of a link, and only web addresses', () => {
  expect(outside('https://www.youtube.com/redirect?event=x&q=https%3A%2F%2Fexample.org%2Fa')).toBe('https://example.org/a')
  expect(outside('https://example.org/redirect?q=1')).toBe('https://example.org/redirect?q=1')
  expect(outside('https://www.youtube.com/redirect?q=javascript%3Aalert(1)')).toBeUndefined()
  expect(outside('https://undefined text')).toBeUndefined()
})

it('reads a post with its pictures, or its poll', () => {
  const image = (url: string) => ({ type: 'BackstageImage', image: [{ url, width: 640 }] })
  expect(toPost({ id: 'p', content: { text: 'Hi' }, attachment: { type: 'PostMultiImage', images: [image('a'), image('b')] } })?.images).toEqual(['a', 'b'])
  expect(toPost({ id: 'p', attachment: { type: 'Poll', choices: [{ text: { text: 'Yes' } }], total_votes: { text: '80K votes' } } })?.poll).toEqual({ choices: ['Yes'], votes: '80K votes' })
  const replies = (reply_button: object) => toPost({ id: 'p', action_buttons: { reply_button } })?.comments
  expect([replies({ text: '1.2K', label: '1,234 comments' }), replies({ label: '1.8K comments' }), replies({ label: '1,8 N bình luận' }), replies({ label: '2 bình luận' }), replies({ label: 'Comment' })]).toEqual(['1.2K', '1.8K', '1,8 N', '2', undefined])
  expect(toPost({})).toBeUndefined()
})
