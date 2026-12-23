/**
 * Small, typed readers over youtubei.js nodes. youtubei.js describes YouTube's many layouts with
 * hundreds of classes; the mappers only need a few fields from each, read defensively, so a
 * layout change gives a missing field instead of a crash.
 */
export type Node = Record<string, unknown>

export function isNode(value: unknown): value is Node {
  return typeof value === 'object' && value !== null
}

export function field(node: unknown, ...path: (string | number)[]): unknown {
  let at: unknown = node
  for (const key of path) {
    if (!isNode(at)) return undefined
    at = (at as Record<string | number, unknown>)[key]
  }
  return at
}

/** Text in any of youtubei.js's shapes: a string, a Text with .text, or runs. */
export function text(value: unknown): string | undefined {
  if (typeof value === 'string') return value || undefined
  if (!isNode(value)) return undefined
  if (typeof value.text === 'string' && value.text) return value.text
  if (Array.isArray(value.runs)) return value.runs.map((run) => text(run) ?? '').join('') || undefined
  if (typeof value.content === 'string') return value.content || undefined
  return undefined
}

/** A picture from a thumbnail list, made absolute: the smallest at least [wanted] wide, else the largest. */
export function picture(value: unknown, wanted = Infinity): string | undefined {
  const list = Array.isArray(value) ? value : isNode(value) && Array.isArray(value.image) ? value.image : undefined
  if (!list?.length) return undefined
  const largestFirst = [...list].filter(isNode).sort((a, b) => Number(b.width ?? 0) - Number(a.width ?? 0))
  const best = largestFirst.findLast((p) => Number(p.width ?? 0) >= wanted) ?? largestFirst[0]
  const url = typeof best?.url === 'string' ? best.url : undefined
  return url?.startsWith('//') ? `https:${url}` : url
}

/** The first value under [key] anywhere below [node]; for ids buried in commands. */
export function find(node: unknown, key: string, accept: (value: unknown) => boolean = () => true, depth = 0): unknown {
  if (!isNode(node) || depth > 12) return undefined
  for (const [k, v] of Object.entries(node)) {
    if (k === key && accept(v)) return v
    const found = find(v, key, accept, depth + 1)
    if (found !== undefined) return found
  }
  return undefined
}
