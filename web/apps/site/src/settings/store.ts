import { create } from 'zustand'
import { persist } from 'zustand/middleware'
import { SKIPPED_BY_DEFAULT, type SegmentCategory } from '@capytube/youtube'

export type Theme = 'auto' | 'light' | 'dark'
export type Language = 'auto' | 'en' | 'vi'
/** The groups of the side list that open and close. */
export type SideGroup = 'you' | 'subscriptions' | 'explore'

/** Every choice the viewer can make; the same switches as the Android app's Settings.kt. */
export interface Prefs {
  theme: Theme
  language: Language
  /** Sound only, no picture: saves most of the data. */
  audioOnly: boolean
  /** The picture cut to fill the player or the screen, with no black bars. */
  fill: boolean
  autoplay: boolean
  /** A video plays, silent, while the pointer rests on its card. */
  previews: boolean
  /** Largest picture to start with, by height; 0 leaves it to the player. */
  quality: number
  /** Speed every video starts at. */
  speed: number
  /** Seconds J, L and the skip buttons move. */
  seekStep: number
  captionsAlways: boolean
  /** Nothing goes into history or recent searches. */
  incognito: boolean
  sponsorBlock: boolean
  sponsorCategories: SegmentCategory[]
  dislikes: boolean
  exitFullscreenAtEnd: boolean
  hideShorts: boolean
  hideWatched: boolean
  hideComments: boolean
  hideRelated: boolean
  pureBlack: boolean
  blockedChannels: { id: string; name: string }[]
  blockedWords: string[]
  /** Newest first. */
  searches: string[]
  closedGroups: SideGroup[]
}

interface Settings extends Prefs {
  update(change: Partial<Prefs>): void
  setTheme(theme: Theme): void
  setAudioOnly(on: boolean): void
  setLanguage(language: Language): void
  addSearch(text: string): void
  removeSearch(text: string): void
}

export const DEFAULTS: Prefs = {
  theme: 'auto', language: 'auto', audioOnly: false, fill: false, autoplay: true, previews: true, quality: 0, speed: 1, seekStep: 10,
  captionsAlways: false, incognito: false, sponsorBlock: true, sponsorCategories: SKIPPED_BY_DEFAULT, dislikes: true,
  exitFullscreenAtEnd: false, hideShorts: false, hideWatched: false, hideComments: false, hideRelated: false,
  pureBlack: false, blockedChannels: [], blockedWords: [], searches: [], closedGroups: ['explore'],
}

/** The viewer's choices, kept in this browser. */
export const useSettings = create<Settings>()(
  persist(
    (set, get) => ({
      ...DEFAULTS,
      update: (change) => set(change),
      setTheme: (theme) => set({ theme }),
      setAudioOnly: (audioOnly) => set({ audioOnly }),
      setLanguage: (language) => set({ language }),
      addSearch: (text) => !get().incognito && set(({ searches }) => ({ searches: [text, ...searches.filter((s) => s !== text)].slice(0, 15) })),
      removeSearch: (text) => set(({ searches }) => ({ searches: searches.filter((s) => s !== text) })),
    }),
    { name: 'capytube-settings' },
  ),
)

/** The language in use: the chosen one, or the browser's when it is one we speak. */
export function effectiveLanguage(choice: Language): 'en' | 'vi' {
  if (choice !== 'auto') return choice
  return navigator.language.toLowerCase().startsWith('vi') ? 'vi' : 'en'
}
