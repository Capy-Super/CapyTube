// Prints how YouTube describes a live stream and a channel's video lockups, for the mappers.
import { Innertube } from 'youtubei.js'
const yt = await Innertube.create({ lang: 'en', location: 'VN', retrieve_player: false })
const info = await yt.getInfo(process.argv[2] ?? 'jfKfPfyJRdk')
const b = info.basic_info
console.log('live:', JSON.stringify({ is_live: b.is_live, is_live_content: b.is_live_content, is_upcoming: b.is_upcoming, duration: b.duration, is_post_live_dvr: b.is_post_live_dvr }))
console.log('hls:', Boolean(info.streaming_data?.hls_manifest_url), 'dash:', Boolean(info.streaming_data?.dash_manifest_url))
const tab = await (await yt.getChannel('UCBJycsmduvYEL83R_U4JriQ')).getVideos()
const l = tab.videos[0]
console.log('channel lockup rows:', JSON.stringify(l.metadata?.metadata?.metadata_rows?.map((r) => r.metadata_parts?.map((p) => p.text?.toString()))))
