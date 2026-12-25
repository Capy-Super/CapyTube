/** Seconds to wait before asking again for a piece of video that failed, by how many failed in a row. */
const WAITS = [0.5, 1.5, 3]

/**
 * How long to wait before the player tries again, or null when only starting over can help. Never
 * null while there is video [ahead] (seconds): starting over throws it away.
 */
export function retryAfter(failures: number, status: number | undefined, ahead: number): number | null {
  // 401 and 403: the address or the token is refused; the same request would soon be refused again.
  const wait = status === 401 || status === 403 ? undefined : WAITS[failures]
  return wait ?? (ahead > 2 ? Math.min(5, ahead - 1) : null)
}

/** Seconds of video loaded after [at], in the part that is playing. */
export function loadedAhead(buffered: Pick<TimeRanges, 'length' | 'start' | 'end'>, at: number): number {
  for (let i = 0; i < buffered.length; i++) if (buffered.start(i) <= at + 0.1 && buffered.end(i) > at) return buffered.end(i) - at
  return 0
}

export interface Sample {
  /** The viewer wants it to move: not paused, not at its end. */
  wanted: boolean
  /** Where the picture is, in seconds. */
  at: number
  /** Bytes of video received so far. */
  bytes: number
}

/**
 * Notices video that should move and does not. Silence from the network is given up on soon; while
 * bytes still arrive (a slow line, a sharp picture) it waits longer, but not for ever: a decoder
 * that hangs also looks like this.
 */
export class StallWatch {
  private last: Sample | null = null
  private stoodSince = 0
  private quietSince = 0

  constructor(private readonly quiet = 12_000, private readonly longest = 30_000) {}

  /** Whether playback is stuck as of [now] (ms). */
  stuck(now: number, sample: Sample): boolean {
    const { last } = this
    this.last = sample
    if (!last || !sample.wanted || !last.wanted || sample.at !== last.at) {
      this.stoodSince = this.quietSince = now
      return false
    }
    if (sample.bytes !== last.bytes) this.quietSince = now
    return now - this.quietSince >= this.quiet || now - this.stoodSince >= this.longest
  }
}
