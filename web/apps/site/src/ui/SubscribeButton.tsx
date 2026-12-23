import { AnimatePresence, motion } from 'motion/react'
import { useLibrary, type SavedChannel } from '../library/store'
import { useT } from '../i18n'
import { Icon } from './Icon'

/** Subscribe to a channel on this computer; no account needed. */
export function SubscribeButton({ channel }: { channel: SavedChannel }) {
  const t = useT()
  const subscribed = useLibrary((s) => s.subscriptions.some((c) => c.id === channel.id))
  const toggle = useLibrary((s) => s.toggleSubscription)
  return (
    <motion.button layout onClick={() => toggle(channel)} aria-pressed={subscribed} whileTap={{ scale: 0.95 }}
      className={`btn overflow-hidden ${subscribed ? '' : 'btn-main'}`}>
      <AnimatePresence initial={false} mode="popLayout">
        {subscribed && (
          <motion.span key="check" initial={{ scale: 0, opacity: 0 }} animate={{ scale: 1, opacity: 1 }} exit={{ scale: 0, opacity: 0 }}>
            <Icon name="check" size={16} />
          </motion.span>
        )}
      </AnimatePresence>
      {t(subscribed ? 'subscribed' : 'subscribe')}
    </motion.button>
  )
}
