import { describe, expect, it } from 'vitest'
import { allows, clock, frameAt, isMix, mixSeed, NO_FILTER, plain, seconds, type Video } from './index'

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

describe('seek pictures', () => {
  const board = { url: 'https://i/$M.jpg', width: 320, height: 180, count: 128, every: 5, columns: 3, rows: 3 }
  it('finds the sheet and the place on it', () => {
    expect(frameAt(board, 0)).toEqual({ sheet: 'https://i/0.jpg', x: 0, y: 0 })
    expect(frameAt(board, 24)).toEqual({ sheet: 'https://i/0.jpg', x: 320, y: 180 })
    expect(frameAt(board, 45)).toEqual({ sheet: 'https://i/1.jpg', x: 0, y: 0 })
  })
  it('stays on the last picture past the end', () => {
    expect(frameAt(board, 9999)).toEqual({ sheet: 'https://i/14.jpg', x: 320, y: 0 })
  })
})
