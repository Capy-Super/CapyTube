import { channelPosts } from '@capytube/youtube'
import type { Post } from '@capytube/core'
import { useYouTube } from '../../shared/youtube'
import { useFeed } from '../../shared/useFeed'
import { useT } from '../../i18n'
import { FeedCard } from '../../ui/Cards'
import { FeedEnd } from '../../ui/FeedEnd'
import { Icon } from '../../ui/Icon'
import { Message } from '../../ui/Message'
import { RichText } from '../../ui/RichText'

/** What the channel wrote, newest first. */
export function Posts({ id }: { id: string }) {
  const t = useT()
  const yt = useYouTube()
  const feed = useFeed<Post>({ queryKey: ['channel-posts', id], first: () => channelPosts(yt, id), staleTime: Infinity, gcTime: 60 * 60_000 })
  if (feed.failed) return <Message text={t('loadError')} onRetry={() => void feed.refetch()} />
  if (feed.isPending) return <PostsSkeleton />
  if (feed.items.length === 0) return <Message text={t('nothingHere')} />
  return (
    <div className="w-full max-w-2xl animate-[ambient_260ms_ease-out]">
      <ul className="flex flex-col gap-4">{feed.items.map((post) => <li key={post.id}><PostCard post={post} /></li>)}</ul>
      <FeedEnd feed={feed} skeleton={<PostsSkeleton count={1} />} />
    </div>
  )
}

function PostCard({ post: p }: { post: Post }) {
  const t = useT()
  return (
    <article className="flex flex-col gap-3 rounded-3xl border border-line bg-card p-4">
      {p.published && <p className="text-[12.5px] text-muted">{p.published}</p>}
      {p.text && <p className="whitespace-pre-line break-words text-[14px] leading-relaxed"><RichText text={p.text} times={false} /></p>}
      {p.images.length > 0 && (
        <div className="flex snap-x gap-2 overflow-x-auto rounded-xl">
          {p.images.map((src) => <img key={src} src={src} alt="" loading="lazy" className={`h-[420px] min-w-40 snap-start rounded-xl bg-fill object-contain ${p.images.length > 1 ? 'max-w-[80%]' : 'max-w-full'}`} />)}
        </div>
      )}
      {p.poll && (
        <div className="flex flex-col gap-1.5">
          {p.poll.choices.map((choice, i) => <p key={i} className="rounded-xl bg-fill px-3 py-2 text-[13.5px]">{choice}</p>)}
          {p.poll.votes && <p className="text-[12.5px] text-muted">{p.poll.votes}</p>}
        </div>
      )}
      {p.item && <FeedCard item={p.item} layout="compact" />}
      {(p.likes || p.comments) && (
        <p className="flex items-center gap-4 text-[12.5px] text-muted">
          {p.likes && <span className="flex items-center gap-1.5" aria-label={t('likes', p.likes)}><Icon name="like" size={15} />{p.likes}</span>}
          {p.comments && <span className="flex items-center gap-1.5" aria-label={t('commentCount', p.comments)}><Icon name="comment" size={15} />{p.comments}</span>}
        </p>
      )}
    </article>
  )
}

function PostsSkeleton({ count = 3 }: { count?: number }) {
  return <div className="flex w-full max-w-2xl flex-col gap-4" aria-busy="true">{Array.from({ length: count }, (_, i) => <div key={i} className="skeleton h-56 rounded-3xl" />)}</div>
}
