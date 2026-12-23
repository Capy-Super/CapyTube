import { AnimatePresence, motion } from 'motion/react'
import { useLibrary, type SavedChannel } from '../library/store'
import { useAccount, useAccountSubscribed, useAccountSubscription } from '../shared/youtube'
import { useT } from '../i18n'
import { Icon } from './Icon'

/** Subscribe to a channel: on YouTube for the signed-in account, else on this computer. */
export function SubscribeButton({ channel }: { channel: SavedChannel }) {
  const t = useT()
  const { profile, loading } = useAccount()
  const onAccount = useAccountSubscribed(channel.id)
  const change = useAccountSubscription(channel)
  const local = useLibrary((s) => s.subscriptions.some((c) => c.id === channel.id))
  const toggle = useLibrary((s) => s.toggleSubscription)
  const subscribed = profile ? Boolean(onAccount) : local
  // Not known yet: keep its place rather than say "Subscribe" about a channel already subscribed to.
  const known = !loading && (!profile || onAccount !== undefined)
  return (
    // The frame-by-frame size change must not be eased a second time by .btn's own transition.
    <motion.button layout layoutDependency={subscribed} transition={{ type: 'spring', visualDuration: 0.3, bounce: 0.15 }} style={{ borderRadius: 8, transitionProperty: 'background-color, color' }} onClick={() => (profile ? change.mutate(!subscribed) : toggle(channel))} aria-pressed={subscribed} disabled={change.isPending} whileTap={{ scale: 0.95 }}
      className={`btn overflow-hidden ${subscribed ? 'btn-quiet' : 'btn-main'} ${known ? '' : 'invisible'}`}>
      <AnimatePresence initial={false} mode="popLayout">
        {subscribed && (
          <motion.span key="check" initial={{ scale: 0, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} exit={{ scale: 0, opacity: 0 }}>
            <Icon name="check" size={16} />
          </motion.span>
        )}
      </AnimatePresence>
      <motion.span layout="position" layoutDependency={subscribed}>{t(subscribed ? 'subscribed' : 'subscribe')}</motion.span>
    </motion.button>
  )
}
