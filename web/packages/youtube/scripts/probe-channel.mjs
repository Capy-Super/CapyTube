// Prints what a channel page and its RSS feed return, to keep the channel mapper honest.
import { Innertube } from 'youtubei.js'
const yt = await Innertube.create({ lang: 'en', location: 'VN', retrieve_player: false })
const id = process.argv[2] ?? 'UCSJ4gkVC6NrvII8umztf0Ow'
const channel = await yt.getChannel(id)
const h = channel.header
console.log('header type:', h?.type, '| keys:', Object.keys(h ?? {}).join(','))
console.log('metadata:', JSON.stringify({ title: channel.metadata.title, avatar: channel.metadata.avatar?.[0]?.url, desc: channel.metadata.description?.slice(0, 60), url: channel.metadata.vanity_channel_url }))
if (h?.content) console.log('page header content keys:', Object.keys(h.content).join(','), '| banner', Boolean(h.content.banner), '| metadata rows', JSON.stringify(h.content.metadata?.metadata_rows?.map((r) => r.metadata_parts?.map((p) => p.text?.toString()))))
console.log('tabs:', channel.tabs.join(','), '| has videos', channel.has_videos)
const videos = await channel.getVideos()
const types = (list) => Object.entries(list.reduce((m, n) => ((m[n.type] = (m[n.type] ?? 0) + 1), m), {})).map(([k, v]) => `${k}×${v}`).join(' ')
console.log('videos tab:', types(videos.videos ?? []), '| more', videos.has_continuation)
const rss = await fetch(`https://www.youtube.com/feeds/videos.xml?channel_id=${id}`)
const xml = await rss.text()
console.log('rss:', rss.status, (xml.match(/<entry>/g) ?? []).length, 'entries; first:', xml.match(/<entry>[\s\S]*?<\/entry>/)?.[0].slice(0, 700))
