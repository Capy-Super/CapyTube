import { expect, it } from 'vitest'
import { Parser } from 'youtubei.js/web'
import { YouTube } from './client'
import { toItem } from './mappers'

it('keeps what youtubei.js drops: the verified tick, and the views and sharp picture of a Short', () => {
  const row = { metadataParts: [{ text: { content: 'Pc gaming' }, icon: { name: 'CHECK_CIRCLE_FILLED' } }, { text: { content: '6.4K' } }] }
  expect(Parser.parseItem({ contentMetadataViewModel: { metadataRows: [row] } })).toMatchObject({ metadata_rows: [{ metadata_parts: [{ icon: 'CHECK_CIRCLE_FILLED' }, {}] }] })
  const short = { entityId: 'e', onTap: { innertubeCommand: { reelWatchEndpoint: { videoId: 'KSPSCq-_zaI' } } }, overlayMetadata: { primaryText: { content: 'Hi' }, secondRow: { metadataParts: [{ text: { content: '600K views' } }] } }, thumbnailViewModel: { thumbnailViewModel: { image: { sources: [{ url: 'oar3', width: 405, height: 720 }] } } } }
  expect(toItem(Parser.parseItem({ shortsLockupViewModel: short }))).toMatchObject({ id: 'KSPSCq-_zaI', title: 'Hi', views: '600K views', thumbnail: 'oar3' })
})

it('takes no guest answer for the account: renews the sign-in once and asks again, or says it is over', async () => {
  const answer = (signedIn: boolean) => new Response(`{"params":[{"key":"logged_in","value":"${signedIn ? 1 : 0}"}]}`)
  const make = (renews: boolean) => {
    const seen = { good: false, renewed: 0, states: [] as string[] }
    const yt = new YouTube({
      fetch: async () => answer(seen.good),
      mint: async () => [],
      renew: async () => { seen.renewed++; seen.good = renews; return renews },
    }, 'en')
    yt.onSignIn((state) => seen.states.push(state))
    return { yt, seen }
  }
  const headers = { cookie: 'SAPISID=x' }
  const guide = 'https://www.youtube.com/youtubei/v1/guide?alt=json'
  const well = make(true)
  const both = await Promise.all([well.yt.fetch(guide, { headers }), well.yt.fetch('https://www.youtube.com/?hl=en', { headers })])
  expect(await both[0].text()).toContain('"1"')
  expect(await both[1].text()).toContain('"1"')
  expect(well.seen).toMatchObject({ renewed: 1, states: ['renewed'] })
  const over = make(false)
  await expect(over.yt.fetch(guide, { headers })).rejects.toThrow('ended')
  expect(over.seen.states).toEqual(['ended'])
  // A guest's own calls, and those that say nothing about the account, pass as they are.
  await over.yt.fetch(guide)
  await over.yt.fetch('https://www.youtube.com/youtubei/v1/player', { headers })
  expect(over.seen.renewed).toBe(1)
})
