import type { FeedItem } from './types'

/**
 * What stays out of lists: blocked channels and words, and, outside pages opened on purpose
 * ([browsing]), Shorts and watched videos when asked. Same rules as the Android app's FeedFilter.
 */
export interface FeedFilter {
  channels: ReadonlySet<string>
  words: readonly string[]
  hideShorts: boolean
  watched: ReadonlySet<string>
}

export const NO_FILTER: FeedFilter = { channels: new Set(), words: [], hideShorts: false, watched: new Set() }

/** Lower case without accents, so "Nhạc" is blocked by "nhac". */
export function plain(text: string): string {
  return text.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLowerCase().trim()
}

export function allows(filter: FeedFilter, item: FeedItem, browsing = false): boolean {
  const clean = (title: string) => filter.words.length === 0 || filter.words.every((word) => !plain(title).includes(word))
  switch (item.kind) {
    case 'video':
      return !(item.channel.id && filter.channels.has(item.channel.id)) && clean(item.title) &&
        (browsing || (!(filter.hideShorts && item.isShort) && !filter.watched.has(item.id)))
    case 'channel':
      return !filter.channels.has(item.id) && clean(item.name)
    case 'playlist':
      return clean(item.title)
  }
}
