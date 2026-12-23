import { MotionConfig, motion } from 'motion/react'
import { useId } from 'react'
import { Arrows } from './Slider'
import { useSlide } from './useSlide'

/** Plain words on a hairline; a short line glides to the one that is open. Too many slide sideways. */
export function Tabs<T extends string>({ label, tabs, value, onChange }: { label: string; tabs: { value: T; label: string }[]; value?: T; onChange(tab: T): void }) {
  const line = useId()
  const { attach, measure, more, slide } = useSlide()
  return (
    <MotionConfig reducedMotion="user">
      <nav ref={attach} onScroll={measure} aria-label={label} className="-mb-px flex min-w-0 flex-1 gap-6 overflow-x-auto [scrollbar-width:none]"
        style={{ maskImage: `linear-gradient(to right, transparent, #000 ${more.left ? 40 : 0}px, #000 calc(100% - ${more.right ? 40 : 0}px), transparent)` }}>
        {tabs.map((tab) => (
          <button key={tab.value} aria-current={tab.value === value ? 'page' : undefined}
            onClick={(e) => { e.currentTarget.scrollIntoView({ inline: 'nearest', block: 'nearest', behavior: 'smooth' }); onChange(tab.value) }}
            className={`relative h-11 shrink-0 text-[14.5px] font-semibold transition-colors duration-200 focus-visible:outline-offset-[-2px] ${tab.value === value ? 'text-fg' : 'text-muted hover:text-fg'}`}>
            {tab.label}
            {tab.value === value && <motion.span layoutId={line} className="absolute inset-x-0 bottom-0 h-[2.5px] bg-accent" style={{ borderRadius: 2 }} transition={{ type: 'spring', visualDuration: 0.32, bounce: 0.18 }} />}
          </button>
        ))}
      </nav>
      {(more.left || more.right) && <span className="flex h-11 shrink-0 items-center gap-1"><Arrows more={more} slide={slide} /></span>}
    </MotionConfig>
  )
}
