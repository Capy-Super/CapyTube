import { motion } from 'motion/react'
import { useEffect } from 'react'

/** CapyTube's head pops up while tangerine paint spreads out from it; once per visit. */
export function Splash({ onDone }: { onDone(): void }) {
  useEffect(() => {
    const timer = setTimeout(onDone, 1500)
    return () => clearTimeout(timer)
  }, [onDone])
  const blobs = ['#F7B06C', '#E78E48', '#F2B27A', '#D17F3C']
  return (
    <motion.div className="fixed inset-0 z-50 grid place-items-center overflow-hidden bg-bg" exit={{ opacity: 0 }} transition={{ duration: 0.35 }}>
      {blobs.map((color, i) => (
        <motion.div key={color} className="absolute size-72 rounded-full blur-3xl"
          style={{ background: color }}
          initial={{ opacity: 0.7, scale: 0.2, x: 0, y: 0 }}
          animate={{ opacity: 0, scale: 2.4, x: Math.cos((i / 4) * Math.PI * 2) * 180, y: Math.sin((i / 4) * Math.PI * 2) * 180 }}
          transition={{ duration: 1.4, ease: 'easeOut' }} />
      ))}
      <motion.img src={`${import.meta.env.BASE_URL}logo.svg`} alt="CapyTube" className="relative size-28 rounded-[28%] shadow-soft"
        initial={{ scale: 0.4, rotate: -18, opacity: 0 }} animate={{ scale: 1, rotate: 0, opacity: 1 }}
        transition={{ type: 'spring', stiffness: 260, damping: 14 }} />
    </motion.div>
  )
}
