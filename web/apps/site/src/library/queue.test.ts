import { expect, it } from 'vitest'
import { useQueue } from './queue'

it('keeps videos in the order they were added, each once', () => {
  const video = (id: string) => ({ kind: 'video' as const, id, title: id, channel: { name: '' }, thumbnail: '', duration: 1 })
  const { add, remove } = useQueue.getState()
  const ids = () => useQueue.getState().videos.map((v) => v.id)
  add(video('a')); add(video('b')); add(video('a'))
  expect(ids()).toEqual(['b', 'a'])
  remove('b'); remove('gone')
  expect(ids()).toEqual(['a'])
})
