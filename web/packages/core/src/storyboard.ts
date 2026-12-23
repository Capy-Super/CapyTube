/** Small pictures of a whole video, laid out in sheets, for the seek bar. */
export interface Storyboard {
  /** A sheet's address, with $M for its number. */
  url: string
  width: number
  height: number
  count: number
  /** Seconds between two pictures. */
  every: number
  columns: number
  rows: number
}

/** The picture for a moment: its sheet, and where it lies on it. */
export function frameAt(board: Storyboard, seconds: number): { sheet: string; x: number; y: number } {
  const n = Math.min(board.count - 1, Math.max(0, Math.floor(seconds / board.every)))
  const perSheet = board.columns * board.rows
  const place = n % perSheet
  return {
    sheet: board.url.replace('$M', String(Math.floor(n / perSheet))),
    x: (place % board.columns) * board.width,
    y: Math.floor(place / board.columns) * board.height,
  }
}
