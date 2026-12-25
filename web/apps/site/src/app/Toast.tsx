import { useEffect } from 'react'
import { useToast } from '../shared/toast'

export function Toast() {
  const { text, count } = useToast()
  useEffect(() => {
    if (!text) return
    const timer = setTimeout(() => useToast.setState({ text: '' }), 2600)
    return () => clearTimeout(timer)
  }, [text, count])
  return (
    <div role="status" className="pointer-events-none fixed inset-x-0 bottom-6 z-40 flex justify-center">
      {text && <p key={count} className="glass-float pop-in rounded-2xl px-4 py-2.5 text-[14px] font-semibold">{text}</p>}
    </div>
  )
}
