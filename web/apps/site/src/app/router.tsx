import { createHashHistory, createRootRoute, createRoute, createRouter } from '@tanstack/react-router'
import { BrokenShell, Shell } from './Shell'
import { ExplorePage, HomePage } from '../features/home'
import { SearchPage } from '../features/search'
import { ShortsPage, WatchPage } from '../features/watch'
import { CapySettingsPage, SettingsPage } from '../features/settings'
import { PlaylistPage } from '../features/playlist'

import { PageError } from '../ui/Message'
import { ChannelPage } from '../features/channel'
import type { ChannelTab } from '@capytube/core'
import { HistoryPage, LibraryPage, PlaylistsPage, SubscriptionsPage } from '../features/library'
import type { SearchKind } from '@capytube/youtube'

const root = createRootRoute({ component: Shell, errorComponent: BrokenShell })

const home = createRoute({ getParentRoute: () => root, path: '/', component: HomePage, validateSearch: (s: Record<string, unknown>): { topic?: string } => ({ topic: typeof s.topic === 'string' ? s.topic : undefined }) })

const search = createRoute({
  getParentRoute: () => root,
  path: '/search',
  validateSearch: (s: Record<string, unknown>): { q: string; kind?: SearchKind } => ({
    q: typeof s.q === 'string' ? s.q : '',
    kind: ['video', 'channel', 'playlist'].includes(s.kind as string) ? (s.kind as SearchKind) : undefined,
  }),
  component: SearchPage,
})

const watch = createRoute({
  getParentRoute: () => root,
  path: '/watch',
  validateSearch: (s: Record<string, unknown>): { v: string; list?: string; t?: number } => ({
    v: typeof s.v === 'string' ? s.v : '',
    list: typeof s.list === 'string' ? s.list : undefined,
    t: typeof s.t === 'number' ? s.t : undefined,
  }),
  component: WatchPage,
})

const settings = createRoute({ getParentRoute: () => root, path: '/settings', component: SettingsPage })
const capySettings = createRoute({ getParentRoute: () => root, path: '/settings/capytube', component: CapySettingsPage })
const playlist = createRoute({
  getParentRoute: () => root,
  path: '/playlist',
  validateSearch: (s: Record<string, unknown>): { list: string } => ({ list: typeof s.list === 'string' ? s.list : '' }),
  component: PlaylistPage,
})
const shorts = createRoute({
  getParentRoute: () => root,
  path: '/shorts',
  validateSearch: (s: Record<string, unknown>): { v?: string } => ({ v: typeof s.v === 'string' ? s.v : undefined }),
  component: ShortsPage,
})
const channel = createRoute({
  getParentRoute: () => root,
  path: '/channel/$id',
  validateSearch: (s: Record<string, unknown>): { tab?: ChannelTab; q?: string } => ({
    tab: typeof s.tab === 'string' ? (s.tab as ChannelTab) : undefined,
    // A number typed into the search comes back from the address as one.
    q: s.q === undefined || s.q === '' ? undefined : String(s.q),
  }),
  component: ChannelPage,
})
const subscriptions = createRoute({ getParentRoute: () => root, path: '/subscriptions', component: SubscriptionsPage })
const explore = createRoute({ getParentRoute: () => root, path: '/explore/$topic', component: ExplorePage })
const history = createRoute({ getParentRoute: () => root, path: '/history', component: HistoryPage })
const playlists = createRoute({ getParentRoute: () => root, path: '/playlists', component: PlaylistsPage })
const library = createRoute({ getParentRoute: () => root, path: '/library', component: LibraryPage })

export const router = createRouter({
  routeTree: root.addChildren([home, search, watch, settings, capySettings, playlist, shorts, channel, subscriptions, library, history, playlists, explore]),
  history: createHashHistory(),
  scrollRestoration: true,
  defaultErrorComponent: PageError,
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}

export const routes = { search, watch }
