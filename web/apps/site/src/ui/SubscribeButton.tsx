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
      className={`flex h-9 shrink-0 items-center gap-1.5 overflow-hidden whitespace-nowrap rounded-full px-4 text-[13.5px] font-semibold transition-colors ${subscribed ? 'bg-fill text-fg hover:bg-[var(--line)]' : 'bg-fg text-[var(--bg)] hover:opacity-85'}`}>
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
