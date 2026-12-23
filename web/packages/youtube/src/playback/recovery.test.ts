import { expect, test } from 'vitest'
import { retryAfter, StallWatch } from './recovery'

test('a failed piece is asked for again, later each time, then given up', () => {
  expect([0, 1, 2, 3].map((n) => retryAfter(n))).toEqual([0.5, 1.5, 3, null])
  expect(retryAfter(0, 403)).toBeNull()
  expect(retryAfter(0, 500)).toBe(0.5)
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
