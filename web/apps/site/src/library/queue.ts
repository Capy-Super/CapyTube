import { create } from 'zustand'
import type { Video } from '@capytube/core'

interface Waiting {
  videos: Video[]
  add(video: Video): void
  remove(id: string): void
}

/** Videos lined up to play next, as YouTube's queue: gone when the app closes. */
export const useQueue = create<Waiting>()((set) => ({
  videos: [],
  // Added again, it moves to the end instead of standing there twice.
  add: (video) => set(({ videos }) => ({ videos: [...videos.filter((v) => v.id !== video.id), video] })),
  remove: (id) => set(({ videos }) => (videos.some((v) => v.id === id) ? { videos: videos.filter((v) => v.id !== id) } : {})),
}))
