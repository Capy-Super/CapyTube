import { useMutation, useQuery, useQueryClient, type InfiniteData } from '@tanstack/react-query'
import { useState } from 'react'
import type { Comment, Page, Rating } from '@capytube/core'
import { comments, nextPage, rateComment, writeComment, type CommentSort } from '@capytube/youtube'
import { useAccount, useYouTube } from '../../shared/youtube'
import { note } from '../../shared/diagnostics'
import { useFeed } from '../../shared/useFeed'
import { useT } from '../../i18n'
import { FeedEnd } from '../../ui/FeedEnd'
import { Icon } from '../../ui/Icon'
import { Segmented } from '../../ui/Segmented'
import { links } from '../../ui/links'
import { RichText } from '../../ui/RichText'
import { RatingIcon } from './Rating'

/** A video's comments, top or newest first, more as the column scrolls, replies on demand. */
export function Comments({ videoId }: { videoId: string }) {
  const t = useT()
  const yt = useYouTube()
  const [sort, setSort] = useState<CommentSort>('top')
  const list = useFeed<Comment, Page<Comment> & { count?: string; canWrite: boolean }>({ queryKey: ['comments', videoId, sort], first: () => comments(yt, videoId, sort) })
  const count = list.first?.count
  const { available, profile, signIn } = useAccount()
  // Written just now: YouTube's own list has them the next time it loads.
  const [mine, setMine] = useState<Comment[]>([])

  return (
    <section className="flex flex-col gap-5 pt-2" aria-label={t('comments')}>
      <header className="flex items-center gap-4">
        <h2 className="flex items-center gap-2 text-[17px] font-bold">{t('comments')}{count && <span className="font-medium text-muted">{count}</span>}</h2>
        <Segmented<CommentSort> label={t('sortBy')} value={sort} onChange={setSort} options={[{ value: 'top', label: t('topComments') }, { value: 'newest', label: t('newestFirst') }]} />
      </header>
      {list.first?.canWrite && profile ? <Composer to={videoId} label={t('addComment')} onWritten={(c) => setMine([c, ...mine])} />
        : available && !profile && list.first && <button className="btn self-start" onClick={signIn}><Icon name="user" size={16} />{t('signInToComment')}</button>}
      {list.failed ? <p className="flex items-center gap-3 text-[14px] text-muted">{t('commentsOff')}<button className="btn" onClick={() => void list.refetch()}>{t('retry')}</button></p>
        : list.isPending ? <CommentsSkeleton /> : (
          <div>
            <ul className="flex flex-col gap-5">
              {[...mine, ...list.items].map((c) => <li key={c.id}><CommentRow comment={c} /></li>)}
            </ul>
            <FeedEnd feed={list} skeleton={<CommentsSkeleton count={2} />} />
          </div>
        )}
    </section>
  )
}

/** Writing a comment, or an answer to one: a line that grows, its buttons there once it is used. */
function Composer({ to, label, start = '', answer, onWritten, onClose }: { to: string; label: string; start?: string; answer?: boolean; onWritten(comment: Comment): void; onClose?(): void }) {
  const t = useT()
  const yt = useYouTube()
  const { profile } = useAccount()
  const [text, setText] = useState(start)
  const [active, setActive] = useState(Boolean(answer))
  const words = text.trim()
  const close = () => { setText(''); setActive(false); onClose?.() }
  const write = useMutation({
    mutationFn: () => writeComment(yt, to, words),
    onSuccess: () => {
      onWritten({ id: crypto.randomUUID(), text: words, published: t('justNow'), author: { id: profile?.channelId, name: profile?.handle ?? profile?.name ?? '', avatar: profile?.photo } })
      close()
    },
    onError: (error) => note(`comment refused: ${error.message}`),
  })
  const send = () => { if (words && !write.isPending) write.mutate() }
  return (
    <form className="flex gap-3" onSubmit={(e) => { e.preventDefault(); send() }}>
      <img src={profile?.photo} alt="" className={`shrink-0 rounded-full bg-fill ${answer ? 'size-7' : 'size-10'}`} />
      <div className="min-w-0 flex-1">
        <textarea value={text} onChange={(e) => setText(e.target.value)} onFocus={(e) => { setActive(true); e.target.setSelectionRange(text.length, text.length) }} autoFocus={answer} rows={1} maxLength={10_000} placeholder={label} aria-label={label} readOnly={write.isPending}
          onKeyDown={(e) => { if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) send(); else if (e.key === 'Escape') close() }}
          className="block max-h-60 w-full resize-none border-b border-line bg-transparent pb-1.5 pt-1 text-[14px] leading-relaxed outline-none transition-colors [field-sizing:content] placeholder:text-muted focus:border-[var(--tangerine)]" />
        {active && (
          <div className="mt-2 flex animate-[ambient_200ms_ease-out] items-center justify-end gap-2">
            {write.isError && <p role="alert" className="mr-auto text-[13px] text-red-500">{t('writeFailed')}</p>}
            <button type="button" className="btn btn-quiet" onClick={close}>{t('cancel')}</button>
            <button className="btn btn-main" disabled={!words || write.isPending}>{t(write.isPending ? 'sending' : 'send')}</button>
          </div>
        )}
      </div>
    </form>
  )
}

/** Like, dislike and answer under a comment; for a visitor only how many like it. */
function Actions({ comment: c, onReply }: { comment: Comment; onReply(): void }) {
  const t = useT()
  const yt = useYouTube()
  const client = useQueryClient()
  const show = (rating: Rating | undefined) => {
    const change = (list: Comment[]) => list.map((one) => (one.id === c.id ? { ...one, rating } : one))
    client.setQueriesData<InfiniteData<Page<Comment>>>({ queryKey: ['comments'] }, (old) => old && { ...old, pages: old.pages.map((page) => ({ ...page, items: change(page.items) })) })
    client.setQueriesData<Page<Comment>>({ queryKey: ['replies'] }, (old) => old && { ...old, items: change(old.items) })
  }
  const rate = useMutation({
    mutationFn: ({ to, was }: { to?: Rating; was?: Rating }) => rateComment(yt, c.id, to, was),
    onMutate: ({ to }) => show(to),
    onError: (error, { was }) => { show(was); note(`comment rating refused: ${error.message}`) },
  })
  const likes = c.rating === 'like' ? c.likesWithMine ?? c.likes : c.likes
  return (
    <div className="mt-1 flex h-7 items-center gap-1 text-[12.5px] text-muted">
      {c.open ? (['like', 'dislike'] as const).map((name) => (
        <button key={name} onClick={() => rate.mutate({ to: c.rating === name ? undefined : name, was: c.rating })} disabled={rate.isPending} aria-pressed={c.rating === name} aria-label={t(name)}
          className={`press flex h-7 items-center gap-1 rounded-md px-1.5 hover:bg-fill hover:text-fg ${name === 'like' ? '-ml-1.5' : ''}`}>
          <RatingIcon name={name} on={c.rating === name} size={15} />{name === 'like' && likes}
        </button>
      )) : c.likes && <span className="flex items-center gap-1"><Icon name="like" size={15} />{c.likes}</span>}
      {c.hearted && <Icon name="heart" size={15} solid className="mx-1 text-red-500" />}
      {c.open && <button onClick={onReply} className="press h-7 rounded-md px-2 font-semibold hover:bg-fill hover:text-fg">{t('reply')}</button>}
    </div>
  )
}

/** One comment. An answer to a [reply] joins its thread, through [onAnswer]. */
function CommentRow({ comment: c, reply = false, onAnswer }: { comment: Comment; reply?: boolean; onAnswer?(comment: Comment): void }) {
  const t = useT()
  const [answering, setAnswering] = useState(false)
  const [mine, setMine] = useState<Comment[]>([])
  const answered = onAnswer ?? ((answer: Comment) => setMine((all) => [...all, answer]))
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
          <span className={`font-semibold ${c.byOwner ? 'rounded-md bg-fill px-1.5 py-px' : ''}`}>{c.author.name}</span>
          {c.published && <span className="text-muted">{c.published}</span>}
        </p>
        <p className="mt-0.5 whitespace-pre-line break-words text-[14px] leading-relaxed"><RichText text={c.text} /></p>
        <Actions comment={c} onReply={() => setAnswering(!answering)} />
        {answering && <div className="my-2"><Composer answer to={c.id} label={t('addReply')} start={reply ? `${c.author.name} ` : ''} onWritten={answered} onClose={() => setAnswering(false)} /></div>}
        {c.replies && !reply && (
          <button onClick={() => setOpen(!open)} className="press mt-1 flex h-7 items-center gap-1 rounded-md px-2 -ml-2 text-[13px] font-semibold text-muted hover:bg-fill hover:text-fg">
            <Icon name="chevronDown" size={16} className={`transition-transform ${open ? 'rotate-180' : ''}`} />{t('replies', c.replyCount ?? '')}
          </button>
        )}
        {open && (
          <div className="mt-3 flex flex-col gap-4">
            {replies.isPending ? <CommentsSkeleton count={1} /> : replies.isError ? (
              <p role="alert" className="flex items-center gap-3 text-[13px] text-muted">{t('moreError')}<button className="btn" onClick={() => void replies.refetch()}>{t('retry')}</button></p>
            ) : replies.data?.items.map((r) => <CommentRow key={r.id} comment={r} reply onAnswer={answered} />)}
          </div>
        )}
        {mine.length > 0 && <div className="mt-3 flex flex-col gap-4">{mine.map((m) => <CommentRow key={m.id} comment={m} reply />)}</div>}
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
