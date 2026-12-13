import { describe, expect, it } from 'vitest'
import { readSubscriptions } from './store'

describe('subscription imports', () => {
  it('reads YouTube Takeout CSV', () => {
    const csv = 'Channel Id,Channel Url,Channel Title\nUCSJ4gkVC6NrvII8umztf0Ow,http://www.youtube.com/channel/UCSJ4gkVC6NrvII8umztf0Ow,Lofi Girl\n'
    expect(readSubscriptions(csv)).toEqual([{ id: 'UCSJ4gkVC6NrvII8umztf0Ow', name: 'Lofi Girl' }])
  })
  it('reads NewPipe / Piped JSON', () => {
    const json = JSON.stringify({ app_version: '0.27', subscriptions: [{ service_id: 0, url: 'https://www.youtube.com/channel/UCSJ4gkVC6NrvII8umztf0Ow', name: 'Lofi Girl' }] })
    expect(readSubscriptions(json)).toEqual([{ id: 'UCSJ4gkVC6NrvII8umztf0Ow', name: 'Lofi Girl' }])
  })
  it('refuses other files', () => {
    expect(() => readSubscriptions('hello\nworld')).toThrow()
  })
})
