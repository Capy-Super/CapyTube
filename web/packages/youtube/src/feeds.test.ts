import { expect, it } from 'vitest'
import type { YouTube } from './client'
import { home, setSubscribed, subscribedIds } from './feeds'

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

const part = (text: string, icon?: string) => ({ text: { text }, icon })
const face = (url: string) => ({ type: 'AvatarView', image: [{ url, width: 68 }] })
const lockup = (id: string, parts: object[], image?: object, content_type = 'VIDEO') =>
  ({ type: 'RichItem', content: { type: 'LockupView', content_id: id, content_type, metadata: { title: { text: id }, image, metadata: { metadata_rows: [{ metadata_parts: parts }] } } } })

it('reads Home: owner, views and date in one row, rows of Shorts, topics; no advertisements', async () => {
  const one = { type: 'DecoratedAvatarView', avatar: face('a') }
  const feed = {
    contents: { type: 'RichGrid', contents: [
      lockup('v1', [part('Pc gaming', 'CHECK_CIRCLE_FILLED'), part('6.4K'), part('4h ago')], one),
      { type: 'RichItem', content: { type: 'AdSlot' } },
      lockup('v2', [part('Dustin'), part('and Nguyen'), part('68K'), part('4d ago')], { type: 'AvatarStackView', avatars: [face('a'), face('b')] }),
      { type: 'RichSection', content: { type: 'RichShelf', title: { text: 'Shorts' }, contents: [{ type: 'RichItem', content: { type: 'ReelItem', video_id: 's1', title: { text: 's1' } } }] } },
      lockup('RDabcdefghijk', [part('A, B, and more'), part('Playlist')], undefined, 'PLAYLIST'),
      lockup('v3', [part('Lofi Girl'), part('611 watching')], one),
    ] },
    filter_nodes: { primary_filters: [{ text: 'Custom feed' }, { text: 'All', is_selected: true }, { text: 'Music' }] },
    applyFilter: async () => ({ page: { on_response_received_actions: [{ contents: [{ type: 'FeedFilterChipBar' }] }, { contents: [lockup('m1', [part('X'), part('1K'), part('1d ago')], one)] }] } }),
  }
  let opened = 0
  const tube = { getHomeFeed: async () => { opened++; return feed } }
  const yt = { innertube: async () => tube } as unknown as YouTube
  const all = await home(yt)
  expect(all.topics).toEqual(['All', 'Music'])
  expect(all.items.map((i) => i.id)).toEqual(['v1', 'v2', 'RDabcdefghijk', 'v3'])
  expect(all.items[0]).toMatchObject({ views: '6.4K', published: '4h ago', channel: { name: 'Pc gaming', verified: true, avatar: 'a' } })
  expect(all.items[1]).toMatchObject({ views: '68K', published: '4d ago', channel: { name: 'Dustin and Nguyen', partner: 'b' } })
  expect(all.items[2]).toMatchObject({ channel: { name: 'A, B, and more · Playlist' } })
  expect(all.items[3]).toMatchObject({ views: '611 watching', channel: { name: 'Lofi Girl' } })
  expect(all.shelves).toMatchObject([{ at: 2, title: 'Shorts', items: [{ id: 's1', isShort: true }] }])
  const music = await home(yt, 'Music')
  expect([music.items.map((i) => i.id), music.topics, opened]).toEqual([['m1'], ['All', 'Music'], 1])
})

it('opens Home again with what it has not shown, from the pages after it', async () => {
  const page = (n: number): object => ({
    contents: { type: 'RichGrid', contents: Array.from({ length: 12 }, (_, i) => lockup(`p${n}v${i}`, [part('X'), part('1K'), part('1d ago')])) },
    has_continuation: n < 3, getContinuation: async () => page(n + 1),
  })
  const tube = { getHomeFeed: async () => page(1) }
  const yt = { innertube: async () => tube } as unknown as YouTube
  const starts: string[] = []
  for (let i = 0; i < 4; i++) {
    const all = await home(yt)
    expect(new Set(all.items.map((v) => v.id)).size).toBe(all.items.length)
    starts.push(all.items[0]!.id)
  }
  // The same answer each time: page two, then three, then all was seen and it starts over.
  expect(starts).toEqual(['p1v0', 'p2v0', 'p3v0', 'p1v0'])
})
