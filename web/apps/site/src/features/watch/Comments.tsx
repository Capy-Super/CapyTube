import { useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { Comment, Page } from '@capytube/core'
import { comments, nextPage, type CommentSort } from '@capytube/youtube'
import { useYouTube } from '../../shared/youtube'
import { useLoadMore } from '../../shared/useLoadMore'
import { useT } from '../../i18n'
import { Icon } from '../../ui/Icon'
import { Segmented } from '../../ui/Segmented'
import { links } from '../../ui/links'
import { RichText } from './RichText'

/** A video's comments, top or newest first, more as the column scrolls, replies on demand. */
export function Comments({ videoId }: { videoId: string }) {
  const t = useT()
  const yt = useYouTube()
  const [sort, setSort] = useState<CommentSort>('top')
  const list = useInfiniteQuery({
    queryKey: ['comments', videoId, sort],
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }): Promise<Page<Comment> & { count?: string }> => (pageParam ? nextPage(pageParam) : comments(yt, videoId, sort)),
    getNextPageParam: (last) => last.next,
  })
  const sentinel = useLoadMore(() => void list.fetchNextPage(), list.hasNextPage && !list.isFetchingNextPage)
  const count = list.data?.pages[0]?.count
  const items = list.data?.pages.flatMap((p) => p.items) ?? []

  return (
    <section className="flex flex-col gap-5 pt-2" aria-label={t('comments')}>
      <header className="flex items-center gap-4">
        <h2 className="flex items-center gap-2 text-[17px] font-bold"><Icon name="comment" size={20} className="text-accent" />{t('comments')}{count && <span className="font-medium text-muted">{count}</span>}</h2>
        <Segmented<CommentSort> label={t('sortBy')} value={sort} onChange={setSort} options={[{ value: 'top', label: t('topComments') }, { value: 'newest', label: t('newestFirst') }]} />
      </header>
      {list.isPending ? <CommentsSkeleton /> : list.isError ? <p className="text-[14px] text-muted">{t('commentsOff')}</p> : (
        <ul className="flex flex-col gap-5">
          {items.map((c) => <li key={c.id}><CommentRow comment={c} /></li>)}
        </ul>
      )}
      <div ref={sentinel} />
      {list.isFetchingNextPage && <CommentsSkeleton count={2} />}
    </section>
  )
}

function CommentRow({ comment: c, reply = false }: { comment: Comment; reply?: boolean }) {
  const t = useT()
  const [open, setOpen] = useState(false)
  // A replies key works once, so its answer is kept for the whole visit.
  const replies = useQuery({ queryKey: ['replies', c.id], queryFn: () => nextPage<Comment>(c.replies!), enabled: open && Boolean(c.replies), staleTime: Infinity, gcTime: Infinity })
  return (
    <div className="flex gap-3">
      <a href={c.author.id ? links.channel(c.author.id) : undefined} className="shrink-0">
        {c.author.avatar ? <img src={c.author.avatar} alt="" loading="lazy" className={`rounded-full bg-fill ${reply ? 'size-7' : 'size-10'}`} />
          : <span className={`block rounded-full bg-fill ${reply ? 'size-7' : 'size-10'}`} />}
      </a>
      <div className="min-w-0 flex-1">
        {c.pinned && <p className="mb-0.5 flex items-center gap-1 text-[12px] text-muted"><Icon name="pin" size={13} />{t('pinned')}</p>}
        <p className="flex items-baseline gap-2 text-[13px]">
          <span className={`font-semibold ${c.byOwner ? 'rounded-full bg-fill px-2 py-px' : ''}`}>{c.author.name}</span>
          {c.published && <span className="text-muted">{c.published}</span>}
        </p>
        <p className="mt-0.5 whitespace-pre-line break-words text-[14px] leading-relaxed"><RichText text={c.text} /></p>
        <div className="mt-1 flex items-center gap-3 text-[12.5px] text-muted">
          <span className="flex items-center gap-1"><Icon name="like" size={15} />{c.likes}</span>
          {c.hearted && <Icon name="heart" size={15} solid className="text-red-500" />}
        </div>
        {c.replies && !reply && (
          <button onClick={() => setOpen(!open)} className="press mt-1.5 flex h-8 items-center gap-1.5 rounded-full px-3 -ml-3 text-[13.5px] font-semibold text-accent hover:bg-accent-soft">
            <Icon name="chevronDown" size={16} className={`transition-transform ${open ? 'rotate-180' : ''}`} />{t('replies', c.replyCount ?? '')}
          </button>
        )}
        {open && (
          <div className="mt-3 flex flex-col gap-4">
            {replies.isPending ? <CommentsSkeleton count={1} /> : replies.data?.items.map((r) => <CommentRow key={r.id} comment={r} reply />)}
          </div>
        )}
      </div>
    </div>
  )
}

function CommentsSkeleton({ count = 4 }: { count?: number }) {
  return (
    <div className="flex flex-col gap-5" aria-busy="true">
      {Array.from({ length: count }, (_, i) => (
        <div key={i} className="flex gap-3"><div className="skeleton size-10 shrink-0 rounded-full" /><div className="flex flex-1 flex-col gap-2"><div className="skeleton h-3 w-40 rounded-full" /><div className="skeleton h-3 w-4/5 rounded-full" /></div></div>
      ))}
    </div>
  )
}
