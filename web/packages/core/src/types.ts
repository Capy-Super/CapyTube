import type { Storyboard } from './storyboard'

/** What CapyTube shows, independent of how YouTube happens to describe it this year. */

export interface Thumbnail {
  url: string
  width: number
  height: number
}

export interface ChannelRef {
  id?: string
  name: string
  avatar?: string
  /** The picture of the channel a video was made with. */
  partner?: string
  verified?: boolean
}

export interface Video {
  kind: 'video'
  id: string
  title: string
  channel: ChannelRef
  thumbnail: string
  /** Seconds; 0 when unknown or live. */
  duration: number
  /** As YouTube wrote it ("1.2M views"), for display. */
  views?: string
  /** As YouTube wrote it ("2 days ago"). */
  published?: string
  isLive?: boolean
  isShort?: boolean
}

export interface Channel {
  kind: 'channel'
  id: string
  name: string
  avatar?: string
  subscribers?: string
}

export interface Playlist {
  kind: 'playlist'
  id: string
  title: string
  thumbnail?: string
  channel?: ChannelRef
  count?: string
  /** A Mix: made by YouTube around [seed], read from "next" rather than as a playlist page. */
  seed?: string
}

export type FeedItem = Video | Channel | Playlist

/** One page of a list; [next] fetches the following page. */
export interface Page<T> {
  items: T[]
  next?: string
}

/** A page of Home: its videos, the rows that stand between them ([at]: after how many), and the topics above. */
export interface HomePage extends Page<FeedItem> {
  shelves: { at: number; title: string; items: FeedItem[] }[]
  topics: string[]
}

/** A channel's own page: who they are, and their videos newest first. */
export interface ChannelDetails {
  channel: Channel
  handle?: string
  description?: string
  banner?: string
  videoCount?: string
  verified?: boolean
  /** The tabs the channel has, in YouTube's order. */
  tabs: ChannelTab[]
  canSearch?: boolean
  /** What its Home tab opens with, and the rows below it. */
  featured?: Video
  shelves: Shelf[]
}

export type ChannelTab = 'home' | 'videos' | 'shorts' | 'streams' | 'releases' | 'podcasts' | 'playlists' | 'posts'

/** One row of a channel's Home; its title leads to a playlist ([list]) or one of the tabs. */
export interface Shelf {
  title: string
  items: FeedItem[]
  list?: string
  tab?: ChannelTab
}

/** What a channel tells about itself, asked for only when someone wants to read it. */
export interface ChannelAbout {
  description?: string
  links: { title: string; url: string }[]
  /** As YouTube wrote them: "Joined 15 Feb 2012", "109,366,495 views", "Vietnam". */
  facts: string[]
}

/** A post on a channel's Posts tab. */
export interface Post {
  id: string
  text: string
  published?: string
  likes?: string
  comments?: string
  images: string[]
  /** A video or playlist the post shows. */
  item?: FeedItem
  poll?: { choices: string[]; votes?: string }
}

export interface Chapter {
  title: string
  start: number
  thumbnail?: string
}

/** The list a video is played from: a playlist or a Mix, with where this video is in it. */
export interface Queue {
  id: string
  title: string
  author?: string
  videos: Video[]
  index: number
}

/** What the account thinks of a video or a comment. */
export type Rating = 'like' | 'dislike'

export interface VideoDetails {
  video: Video
  description: string
  likes?: string
  rating?: Rating
  subscribers?: string
  chapters: Chapter[]
  related: FeedItem[]
  /** When played from a list (?list=). */
  queue?: Queue
  /** What YouTube would play next by itself. */
  autoplay?: string
  /** Pictures for the seek bar, when YouTube has them. */
  storyboard?: Storyboard
}

export interface Comment {
  id: string
  author: ChannelRef
  text: string
  published?: string
  /** Without the account's own like; [likesWithMine] counts it. */
  likes?: string
  likesWithMine?: string
  rating?: Rating
  /** The account may rate and answer it. */
  open?: boolean
  pinned?: boolean
  byOwner?: boolean
  hearted?: boolean
  replyCount?: string
  /** Key for nextPage(): the replies, when there are some. */
  replies?: string
}

export interface PlaylistDetails {
  playlist: Playlist
  description?: string
  views?: string
  updated?: string
  videos: Page<FeedItem>
}

export interface Profile {
  name: string
  handle?: string
  photo?: string
  /** The account's own channel, when it has one. */
  channelId?: string
}

/** A channel in the account's side list; [fresh] when it has videos not yet seen. */
export interface GuideChannel {
  id: string
  name: string
  avatar?: string
  fresh?: boolean
}
