import { useMutation, useQueryClient } from '@tanstack/react-query'
import { motion } from 'motion/react'
import type { Rating, VideoDetails } from '@capytube/core'
import { rateVideo } from '@capytube/youtube'
import { useAccount, useYouTube } from '../../shared/youtube'
import { note } from '../../shared/diagnostics'
import { useLanguage, useT } from '../../i18n'
import { Icon } from '../../ui/Icon'

/** Like or dislike: the thumb fills and springs up when it is given. */
export function RatingIcon({ name, on, size }: { name: Rating; on: boolean; size: number }) {
  return (
    <motion.span key={String(on)} initial={on ? { scale: 0.4, rotate: name === 'like' ? -25 : 25 } : false} animate={{ scale: 1, rotate: 0 }} transition={{ type: 'spring', visualDuration: 0.35, bounce: 0.55 }} className="grid">
      <Icon name={name} size={size} solid={on} className={on ? 'text-accent' : ''} />
    </motion.span>
  )
}

/** Like and dislike under a video: for the signed-in account, on YouTube; signed out, they ask to sign in. */
export function VideoRating({ details: d, dislikes, title }: { details: VideoDetails; dislikes?: number; title?: string }) {
  const t = useT()
  const yt = useYouTube()
  const client = useQueryClient()
  const language = useLanguage()
  const { available, profile, signIn } = useAccount()
  const queryKey = ['video', d.video.id]
  const show = (rating: Rating | undefined) => client.setQueriesData<VideoDetails>({ queryKey }, (old) => old && {
    ...old, rating, likes: old.likes && String(Number(old.likes) + Number(rating === 'like') - Number(old.rating === 'like')),
  })
  const change = useMutation({
    mutationFn: (rating: Rating | undefined) => rateVideo(yt, d.video.id, rating),
    // Shown at once, and taken back when YouTube refuses.
    onMutate: async (rating) => {
      await client.cancelQueries({ queryKey })
      show(rating)
      return { was: d.rating }
    },
    onError: (error, _rating, before) => {
      show(before?.was)
      note(`rating refused: ${error.message}`)
    },
  })
  const press = (rating: Rating) => (profile ? change.mutate(d.rating === rating ? undefined : rating) : signIn())
  const count = (n?: number) => n !== undefined && new Intl.NumberFormat(language, { notation: 'compact', maximumFractionDigits: 1 }).format(n)
  if (!available && !d.likes && dislikes === undefined) return null
  return (
    <span className="btn gap-0 overflow-hidden px-0 hover:bg-[var(--control)] active:scale-100" title={title}>
      {(['like', 'dislike'] as const).map((name) => (
        <button key={name} onClick={() => press(name)} disabled={!available || change.isPending} aria-pressed={d.rating === name} aria-label={t(name)}
          className={`flex h-full items-center gap-1.5 px-3 enabled:hover:bg-fill ${name === 'dislike' ? 'border-l border-line' : ''}`}>
          <RatingIcon name={name} on={d.rating === name} size={16} />{count(name === 'like' ? (d.likes ? Number(d.likes) : undefined) : dislikes)}
        </button>
      ))}
    </span>
  )
}
