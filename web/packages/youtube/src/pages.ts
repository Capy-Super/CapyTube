import type { Page } from '@capytube/core'

/**
 * youtubei.js pages carry their own "get the next page" method; [Page.next] is a key to it, so
 * pages stay plain data that a query cache can hold.
 */
const continuations = new Map<string, () => Promise<Page<unknown>>>()
let counter = 0

export function pageOf<T>(items: T[], more?: () => Promise<Page<T>>): Page<T> {
  if (!more) return { items }
  const key = `c${++counter}`
  continuations.set(key, more as () => Promise<Page<unknown>>)
  return { items, next: key }
}

/** The page behind [key]. A key works until its page has loaded, so one that failed can be asked for again. */
export async function nextPage<T>(key: string): Promise<Page<T>> {
  const more = continuations.get(key)
  if (!more) throw new Error('That page has expired')
  const page = await more()
  continuations.delete(key)
  return page as Page<T>
}
