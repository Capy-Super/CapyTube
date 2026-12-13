import { describe, expect, it } from 'vitest'
import { ago, parseFeed } from './subscriptions'

const xml = `<feed><author><name>Lofi Girl</name></author>
<entry><yt:videoId>abc123</yt:videoId><yt:channelId>UC1</yt:channelId><title>Rain &amp; &quot;beats&quot;</title>
<link rel="alternate" href="https://www.youtube.com/watch?v=abc123"/><author><name>Lofi Girl</name></author>
<published>2026-12-10T00:00:00+00:00</published><media:group><media:statistics views="15800"/></media:group></entry>
<entry><yt:videoId>s1</yt:videoId><yt:channelId>UC1</yt:channelId><title>cat</title>
<link rel="alternate" href="https://www.youtube.com/shorts/s1"/><published>2026-12-12T00:00:00+00:00</published></entry></feed>`

describe('channel feeds', () => {
  const now = Date.parse('2026-12-13T00:00:00Z')
  it('reads videos, decodes titles and marks Shorts', () => {
    const [video, short] = parseFeed(xml, 'en', now)
    expect(video).toMatchObject({ id: 'abc123', title: 'Rain & "beats"', channel: { id: 'UC1', name: 'Lofi Girl' }, views: '15.8K', published: '3 days ago', isShort: false })
    expect(short).toMatchObject({ id: 's1', isShort: true, channel: { name: 'Lofi Girl' } })
  })
  it('says how long ago', () => {
    expect(ago(now - 3600_000, 'en', now)).toBe('1 hour ago')
    expect(ago(now - 40 * 86400_000, 'en', now)).toBe('last month')
  })
})
