import { useCallback, useEffect, useState } from 'react'

/** Seen from this far off; scrollMargin is the same for a column that scrolls by itself (TypeScript does not know it yet). */
const MARGINS: IntersectionObserverInit & { scrollMargin: string } = { rootMargin: '1200px', scrollMargin: '1200px' }

/** Calls [more] when the element given the returned ref comes near the bottom of the screen. */
export function useLoadMore(more: () => unknown, enabled: boolean) {
  const [element, setElement] = useState<HTMLElement | null>(null)
  useEffect(() => {
    if (!element || !enabled) return
    const observer = new IntersectionObserver((entries) => { if (entries.some((e) => e.isIntersecting)) more() }, MARGINS)
    observer.observe(element)
    return () => observer.disconnect()
  }, [element, more, enabled])
  return useCallback((el: HTMLElement | null) => setElement(el), [])
}
