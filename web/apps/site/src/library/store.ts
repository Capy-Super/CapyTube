import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import type { ChannelRef, Video } from '@capytube/core'
import { usePositions } from './positions'

export type SavedChannel = Required<Pick<ChannelRef, 'id' | 'name'>> & { avatar?: string }
export type Watched = Video & { watchedAt: number }

interface Library {
  subscriptions: SavedChannel[]
  history: Watched[]
  watchLater: Video[]
  toggleSubscription(channel: SavedChannel): void
  addSubscriptions(channels: SavedChannel[]): number
  watched(video: Video): void
  clearHistory(): void
  toggleWatchLater(video: Video): void
}

const HISTORY_LIMIT = 500

/**
 * The viewer's own library, kept on this computer as Piped does: subscriptions, history and
 * Watch later work without a Google account and are never sent anywhere.
 */
export const useLibrary = create<Library>()(
  persist(
    (set, get) => ({
      subscriptions: [],
      history: [],
      watchLater: [],
      toggleSubscription: (channel) => set(({ subscriptions }) => ({
        subscriptions: subscriptions.some((c) => c.id === channel.id)
          ? subscriptions.filter((c) => c.id !== channel.id)
          : [...subscriptions, channel].sort((a, b) => a.name.localeCompare(b.name)),
      })),
      addSubscriptions: (channels) => {
        const known = new Set(get().subscriptions.map((c) => c.id))
        const added = channels.filter((c) => !known.has(c.id) && known.add(c.id))
        set(({ subscriptions }) => ({ subscriptions: [...subscriptions, ...added].sort((a, b) => a.name.localeCompare(b.name)) }))
        return added.length
      },
      watched: (video) => set(({ history }) => ({
        history: [{ ...video, watchedAt: Date.now() }, ...history.filter((v) => v.id !== video.id)].slice(0, HISTORY_LIMIT),
      })),
      clearHistory: () => {
        set({ history: [] })
        usePositions.getState().clear()
      },
      toggleWatchLater: (video) => set(({ watchLater }) => ({
        watchLater: watchLater.some((v) => v.id === video.id) ? watchLater.filter((v) => v.id !== video.id) : [video, ...watchLater],
      })),
    }),
    { name: 'capytube-library' },
  ),
)

/**
 * Channels from a subscriptions export: YouTube's Takeout (subscriptions.csv), or the JSON that
 * NewPipe, LibreTube and Piped write. Throws when the file is none of these.
 */
export function readSubscriptions(file: string): SavedChannel[] {
  const idOf = (url: string) => url.match(/(UC[\w-]{22})/)?.[1]
  const text = file.trim()
  if (text.startsWith('{')) {
    const data = JSON.parse(text) as { subscriptions?: { url?: string; name?: string }[] }
    if (!Array.isArray(data.subscriptions)) throw new Error('No subscriptions in this file')
    return data.subscriptions.flatMap((s) => {
      const id = idOf(s.url ?? '')
      return id ? [{ id, name: s.name ?? id }] : []
    })
  }
  const rows = text.split(/\r?\n/).slice(1)
  const channels = rows.flatMap((row) => {
    const [id, , ...title] = row.split(',')
    return id && idOf(id) ? [{ id: idOf(id)!, name: title.join(',').trim() || id }] : []
  })
  if (channels.length === 0) throw new Error('No channels in this file')
  return channels
}
