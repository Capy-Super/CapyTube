import { create } from 'zustand'
import { persist } from 'zustand/middleware'

/** How far a video was watched: at [at] of [of] seconds. */
export interface Position { at: number; of: number }

interface Positions {
  /** Oldest first. */
  videos: Record<string, Position>
  save(id: string, at: number, of: number): void
  clear(): void
}

const LIMIT = 500

/** Where each video was left, on this computer. Apart from the library, as it is written every few seconds. */
export const usePositions = create<Positions>()(
  persist(
    (set) => ({
      videos: {},
      save: (id, at, of) => set(({ videos }) => {
        const kept = Object.entries(videos).filter(([other]) => other !== id).slice(-(LIMIT - 1))
        return { videos: { ...Object.fromEntries(kept), [id]: { at: Math.floor(at), of: Math.floor(of) } } }
      }),
      clear: () => set({ videos: {} }),
    }),
    { name: 'capytube-positions' },
  ),
)

/** Where to go on from, or undefined to start at the beginning: barely begun, all but over, or short. */
export function resumeAt(position: Position | undefined): number | undefined {
  if (!position || position.of < 60 || position.at < 10) return undefined
  return position.of - position.at < Math.max(15, position.of * 0.05) ? undefined : position.at
}
