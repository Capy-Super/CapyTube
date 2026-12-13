import { Innertube } from 'youtubei.js'
const yt = await Innertube.create({ lang: 'en', location: 'VN', retrieve_player: false })
const info = await yt.getInfo('dQw4w9WgXcQ')
const l = info.watch_next_feed.find((n) => n.type === 'LockupView')
const strip = (o, d = 0) => {
  if (d > 6 || o == null || typeof o !== 'object') return o
  if (Array.isArray(o)) return o.slice(0, 2).map((x) => strip(x, d + 1))
  const out = {}
  for (const [k, v] of Object.entries(o)) if (!['on_tap', 'endpoint', 'command', 'renderer_context', 'menu_button', 'accessibility', 'command_runs', 'input_data', 'parsed_runs'].includes(k)) out[k] = strip(v, d + 1)
  return out
}
console.log(JSON.stringify(strip(l), null, 1).slice(0, 4000))
const c = (await yt.getComments('dQw4w9WgXcQ')).contents[0]
console.log(JSON.stringify(strip({ comment: c.comment, has_replies: c.has_replies }), null, 1).slice(0, 1500))
