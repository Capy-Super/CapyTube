import { describe, expect, it } from 'vitest'
import { allows, clock, isMix, mixSeed, NO_FILTER, plain, seconds, type Video } from './index'

const video = (over: Partial<Video> = {}): Video => ({
  kind: 'video', id: 'abcdefghijk', title: 'Nhạc chill', channel: { id: 'UC1', name: 'Capy' }, thumbnail: '', duration: 60, ...over,
})

describe('mixes', () => {
  it('knows a mix from an album playlist', () => {
    expect(isMix('RDdQw4w9WgXcQ')).toBe(true)
    expect(isMix('RDCLAK5uy_abc')).toBe(false)
    expect(isMix('PL123')).toBe(false)
  })
  it('finds the seed video', () => {
    expect(mixSeed('RDdQw4w9WgXcQ')).toBe('dQw4w9WgXcQ')
    expect(mixSeed('RDMMdQw4w9WgXcQ')).toBe('dQw4w9WgXcQ')
    expect(mixSeed('RDAMVMdQw4w9WgXcQ')).toBe('dQw4w9WgXcQ')
    expect(mixSeed('RDEMabc')).toBeUndefined()
  })
})

describe('times', () => {
  it('reads and writes clocks', () => {
    expect(seconds('1:02:03')).toBe(3723)
    expect(seconds('4:05')).toBe(245)
    expect(seconds('LIVE')).toBe(0)
    expect(clock(3723)).toBe('1:02:03')
    expect(clock(65)).toBe('1:05')
  })
})

describe('filter', () => {
  it('blocks words without accents and channels', () => {
    expect(plain('Nhạc')).toBe('nhac')
    expect(allows({ ...NO_FILTER, words: ['nhac'] }, video())).toBe(false)
    expect(allows({ ...NO_FILTER, channels: new Set(['UC1']) }, video())).toBe(false)
    expect(allows(NO_FILTER, video())).toBe(true)
  })
  it('hides shorts and watched videos only outside pages opened on purpose', () => {
    const filter = { ...NO_FILTER, hideShorts: true, watched: new Set(['seen1234567']) }
    expect(allows(filter, video({ isShort: true }))).toBe(false)
    expect(allows(filter, video({ isShort: true }), true)).toBe(true)
    expect(allows(filter, video({ id: 'seen1234567' }))).toBe(false)
  })
})
