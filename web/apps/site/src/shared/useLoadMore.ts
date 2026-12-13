import { useEffect, useRef } from 'react'

/** Calls [more] when the returned element comes near the bottom of the screen. */
export function useLoadMore(more: () => void, enabled: boolean) {
  const sentinel = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const element = sentinel.current
    if (!element || !enabled) return
    const observer = new IntersectionObserver((entries) => entries.some((e) => e.isIntersecting) && more(), { rootMargin: '1200px' })
    observer.observe(element)
    return () => observer.disconnect()
  }, [more, enabled])
  return sentinel
}
