import { create } from 'zustand'
import type { Update } from '@tauri-apps/plugin-updater'
import { updates } from '../platform'

type Status = 'idle' | 'checking' | 'latest' | 'available' | 'downloading' | 'restarting' | 'failed'

interface Updater {
  status: Status
  update: Update | null
  /** 0–1 while downloading. */
  progress: number
  dismissed: boolean
  check(quiet?: boolean): Promise<void>
  install(): Promise<void>
  dismiss(): void
}

/**
 * CapyTube Desktop's updates: [check] asks GitHub for a newer signed version; [install] downloads
 * it with progress, installs it and starts the app again. Nothing happens on the web.
 */
export const useUpdater = create<Updater>()((set, get) => ({
  status: 'idle',
  update: null,
  progress: 0,
  dismissed: false,
  async check(quiet = false) {
    if (!updates || ['checking', 'downloading', 'restarting'].includes(get().status)) return
    set({ status: 'checking' })
    try {
      const update = await updates.find()
      set({ update, status: update ? 'available' : 'latest', dismissed: quiet ? get().dismissed : false })
    } catch (error) {
      console.warn('CapyTube update check', error)
      set({ status: quiet ? 'idle' : 'failed' })
    }
  },
  async install() {
    const { update } = get()
    if (!updates || !update) return
    set({ status: 'downloading', progress: 0, dismissed: false })
    let total = 0
    let done = 0
    try {
      await update.downloadAndInstall((event) => {
        if (event.event === 'Started') total = event.data.contentLength ?? 0
        else if (event.event === 'Progress') {
          done += event.data.chunkLength
          set({ progress: total ? Math.min(1, done / total) : 0 })
        } else set({ progress: 1 })
      })
      set({ status: 'restarting' })
      await updates.restart()
    } catch (error) {
      console.warn('CapyTube update install', error)
      set({ status: 'failed' })
    }
  },
  dismiss: () => set({ dismissed: true }),
}))
