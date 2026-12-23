import { expect, it } from 'vitest'
import { Parser } from 'youtubei.js/web'
import './client'
import { toItem } from './mappers'

it('keeps what youtubei.js drops: the verified tick, and the views and sharp picture of a Short', () => {
  const row = { metadataParts: [{ text: { content: 'Pc gaming' }, icon: { name: 'CHECK_CIRCLE_FILLED' } }, { text: { content: '6.4K' } }] }
  expect(Parser.parseItem({ contentMetadataViewModel: { metadataRows: [row] } })).toMatchObject({ metadata_rows: [{ metadata_parts: [{ icon: 'CHECK_CIRCLE_FILLED' }, {}] }] })
  const short = { entityId: 'e', onTap: { innertubeCommand: { reelWatchEndpoint: { videoId: 'KSPSCq-_zaI' } } }, overlayMetadata: { primaryText: { content: 'Hi' }, secondRow: { metadataParts: [{ text: { content: '600K views' } }] } }, thumbnailViewModel: { thumbnailViewModel: { image: { sources: [{ url: 'oar3', width: 405, height: 720 }] } } } }
  expect(toItem(Parser.parseItem({ shortsLockupViewModel: short }))).toMatchObject({ id: 'KSPSCq-_zaI', title: 'Hi', views: '600K views', thumbnail: 'oar3' })
})
