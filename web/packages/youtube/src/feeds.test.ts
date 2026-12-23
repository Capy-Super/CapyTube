import { expect, it } from 'vitest'
import type { YouTube } from './client'
import { setSubscribed, subscribedIds } from './feeds'

it('subscribes the account to a channel, ends it, and passes on a refusal', async () => {
  const asked: string[] = []
  const interact = {
    subscribe: async (id: string) => { asked.push(`subscribe ${id}`) },
    unsubscribe: async (id: string) => { asked.push(`unsubscribe ${id}`); if (id === 'refused') throw new Error('403') },
  }
  const yt = { innertube: async () => ({ interact }) } as unknown as YouTube
  await setSubscribed(yt, 'UC1', true)
  await setSubscribed(yt, 'UC1', false)
  expect(asked).toEqual(['subscribe UC1', 'unsubscribe UC1'])
  await expect(setSubscribed(yt, 'refused', false)).rejects.toThrow('403')
})

it('reads every page of the subscribed channels', async () => {
  const last = { channels: [{ author: { id: 'UC3' } }], has_continuation: false }
  const first = { channels: [{ id: 'UC1' }, { id: 'UC2' }], has_continuation: true, getContinuation: async () => last }
  const yt = { innertube: async () => ({ getChannelsFeed: async () => first }) } as unknown as YouTube
  expect(await subscribedIds(yt)).toEqual(['UC1', 'UC2', 'UC3'])
})
