/** "1:02:03" or "4:05" from seconds. */
export function clock(seconds: number): string {
  const s = Math.max(0, Math.floor(seconds))
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const rest = String(s % 60).padStart(2, '0')
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${rest}` : `${m}:${rest}`
}

/** Seconds from "1:02:03" or "4:05"; 0 for anything else ("LIVE", "SHORTS"). */
export function seconds(text: string | undefined): number {
  if (!text || !/^\d+(:\d{1,2}){1,2}$/.test(text.trim())) return 0
  return text.trim().split(':').reduce((total, part) => total * 60 + Number(part), 0)
}

/** "1.2K", "3.4M" in the given language. */
export function compact(count: number, locale: string): string {
  return new Intl.NumberFormat(locale, { notation: 'compact', maximumFractionDigits: 1 }).format(count)
}
