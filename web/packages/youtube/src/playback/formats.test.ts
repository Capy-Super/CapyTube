import { expect, test } from 'vitest'
import { ownSound } from './formats'

const picture = { id: 'picture', has_video: true }
const own = { id: 'own', is_original: true }
const arabic = { id: 'arabic', is_original: false }

test('plays the sound the video was made with, not a dub or an altered copy', () => {
  const louder = { id: 'louder', is_original: true, is_vb: true }
  const even = { id: 'even', is_drc: true, is_original: false }
  expect(ownSound([picture, arabic, louder, even, own])).toEqual([picture, own])
})

test('a video with no original sound keeps what it has', () => {
  expect(ownSound([picture, arabic])).toEqual([picture, arabic])
})
