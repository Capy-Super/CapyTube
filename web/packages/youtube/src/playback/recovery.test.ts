import { expect, test } from 'vitest'
import { loadedAhead, retryAfter, StallWatch } from './recovery'

test('a failed piece is asked for again, later each time, then given up', () => {
  expect([0, 1, 2, 3].map((n) => retryAfter(n, undefined, 0))).toEqual([0.5, 1.5, 3, null])
  expect(retryAfter(0, 403, 0)).toBeNull()
  expect(retryAfter(0, 500, 0)).toBe(0.5)
})

test('nothing is given up while there is video left to play', () => {
  expect(retryAfter(9, undefined, 60)).toBe(5)
  expect(retryAfter(0, 403, 60)).toBe(5)
  // The last try comes just before the end, so what follows does not begin with a wait.
  expect(retryAfter(9, undefined, 3)).toBe(2)
  expect(retryAfter(9, undefined, 1.5)).toBeNull()
})

test('what is loaded ahead is counted in the part that plays', () => {
  const parts = [[0, 10], [50, 80]] as const
  const buffered = { length: 2, start: (i: number) => parts[i]![0], end: (i: number) => parts[i]![1] }
  expect(loadedAhead(buffered, 4)).toBe(6)
  expect(loadedAhead(buffered, 60)).toBe(20)
  expect(loadedAhead(buffered, 30)).toBe(0)
})

test('silence is stuck after 12 s, a slow line after 30 s, a pause or movement never', () => {
  const run = (sample: (s: number) => { wanted: boolean; at: number; bytes: number }) => {
    const watch = new StallWatch()
    for (let s = 0; s <= 60; s++) if (watch.stuck(s * 1000, sample(s))) return s
    return null
  }
  expect(run(() => ({ wanted: true, at: 5, bytes: 9 }))).toBe(12)
  expect(run((s) => ({ wanted: true, at: 5, bytes: s }))).toBe(30)
  expect(run((s) => ({ wanted: true, at: s, bytes: 9 }))).toBeNull()
  expect(run(() => ({ wanted: false, at: 5, bytes: 9 }))).toBeNull()
})
