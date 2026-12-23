import { expect, it } from 'vitest'
import { resumeAt } from './positions'

it('goes on where a video was left, but not at its very start or end, nor in short ones', () => {
  expect(resumeAt({ at: 300, of: 600 })).toBe(300)
  expect(resumeAt({ at: 5, of: 600 })).toBeUndefined()
  expect(resumeAt({ at: 575, of: 600 })).toBeUndefined()
  expect(resumeAt({ at: 30, of: 45 })).toBeUndefined()
  expect(resumeAt(undefined)).toBeUndefined()
})
