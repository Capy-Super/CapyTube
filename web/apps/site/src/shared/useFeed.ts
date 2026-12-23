import { useInfiniteQuery, type QueryKey } from '@tanstack/react-query'
import { useMemo } from 'react'
import type { FeedItem, Page } from '@capytube/core'
import { nextPage } from '@capytube/youtube'
import { useLoadMore } from './useLoadMore'

interface Options<P> {
  queryKey: QueryKey
  /** The first page; the rest follow from its key. */
  first(): Promise<P>
  enabled?: boolean
  staleTime?: number
  gcTime?: number
}

/**
 * A list from YouTube that grows as the page scrolls. What has loaded stays when the next page
 * fails; ui/FeedEnd, at the list's foot, shows the wait and offers to try again.
 */
export function useFeed<T = FeedItem, P extends Page<T> = Page<T>>({ first, ...options }: Options<P>) {
  const query = useInfiniteQuery({
    ...options,
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<P> => (pageParam ? nextPage<T>(pageParam) as Promise<P> : first()),
    getNextPageParam: (last) => last.next,
  })
  const { data, hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = query
  const items = useMemo(() => data?.pages.flatMap((p) => p.items) ?? [], [data])
  const sentinel = useLoadMore(fetchNextPage, hasNextPage && !isFetchingNextPage && !isFetchNextPageError)
  return { items, first: data?.pages[0], sentinel, failed: query.isError && !data, moreFailed: isFetchNextPageError, isPending: query.isPending, isFetchingNextPage, hasNextPage, fetchNextPage, refetch: query.refetch }
}
