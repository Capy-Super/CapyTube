import { useCallback, useRef, useState } from 'react'

/** A track that slides sideways: whether there is more to either side, and a way to go there. */
export function useSlide() {
  const track = useRef<HTMLElement | null>(null)
  const [more, setMore] = useState({ left: false, right: false })
  const measure = useCallback(() => {
    const el = track.current
    if (!el) return
    const left = el.scrollLeft > 4, right = el.scrollLeft + el.clientWidth < el.scrollWidth - 4
    setMore((was) => (was.left === left && was.right === right ? was : { left, right }))
  }, [])
  const attach = useCallback((el: HTMLElement | null) => {
    track.current = el
    if (!el) return
    const watch = new ResizeObserver(measure)
    watch.observe(el)
    return () => watch.disconnect()
  }, [measure])
  const slide = (way: 1 | -1) => track.current?.scrollBy({ left: way * track.current.clientWidth * 0.85, behavior: 'smooth' })
  return { attach, measure, more, slide }
}
