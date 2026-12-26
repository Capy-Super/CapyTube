import { createContext, useContext, useEffect, useMemo, type ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { GuideChannel, Video } from '@capytube/core'
import { YouTube, guideChannels, profile, setSubscribed, setWatchLater, subscribedIds, watchLaterIds } from '@capytube/youtube'
import { account, transport } from '../platform'
import { useLanguage, useT } from '../i18n'
import { useLibrary } from '../library/store'
import { note } from './diagnostics'
import { toast } from './toast'

const Context = createContext<YouTube | null>(null)

/** One YouTube session for the site, in the viewer's language. */
export function YouTubeProvider({ children }: { children: ReactNode }) {
  const language = useLanguage()
  const youtube = useMemo(() => new YouTube(transport, language), []) // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => youtube.reset(language), [youtube, language])
  // Signed in or out: a new session, and every list loads again for the account (or for nobody).
  const client = useQueryClient()
  useEffect(() => {
    const off = account?.onChange(() => {
      youtube.reset()
      void client.resetQueries()
    })
    return () => void off?.then((stop) => stop())
  }, [youtube, client])
  // YouTube dropped the sign-in by itself. Over for good, every list loads again as for nobody, and the way in shows.
  const t = useT()
  useEffect(() => {
    youtube.onSignIn((state) => {
      note(`sign-in ${state}`)
      if (state === 'renewed') return
      toast(t('signedOutByYouTube'))
      void client.resetQueries()
    })
  }, [youtube, client, t])
  return <Context.Provider value={youtube}>{children}</Context.Provider>
}

export function useYouTube(): YouTube {
  const youtube = useContext(Context)
  if (!youtube) throw new Error('useYouTube outside YouTubeProvider')
  return youtube
}

/** The signed-in YouTube account (null for nobody), and the ways in and out; [available] is false on the web. */
export function useAccount() {
  const yt = useYouTube()
  // Asked again for half a minute: a network not up yet when the app opens is not a signed-out account.
  const me = useQuery({ queryKey: ['profile'], queryFn: () => profile(yt), enabled: Boolean(account), staleTime: Infinity, retry: 5 })
  return { available: Boolean(account), profile: me.data ?? null, loading: me.isPending && Boolean(account), signIn: () => void account?.signIn(), signOut: () => void account?.signOut() }
}

/** The channels in the signed-in account's side list (YouTube gives 100 at most); asks nothing for nobody. */
const ACCOUNT_CHANNELS = ['guide-channels']
export function useAccountChannels() {
  const yt = useYouTube()
  const { profile } = useAccount()
  return useQuery({ queryKey: ACCOUNT_CHANNELS, queryFn: async () => { const channels = await guideChannels(yt); note(`side list: ${channels.length} channels`); return channels }, enabled: Boolean(profile), staleTime: 10 * 60_000 })
}

/** Whether the signed-in account is subscribed to a channel; undefined for nobody, or not known yet. */
const SUBSCRIBED_IDS = ['subscribed-ids']
export function useAccountSubscribed(channelId: string): boolean | undefined {
  const yt = useYouTube()
  const { profile } = useAccount()
  return useQuery({ queryKey: SUBSCRIBED_IDS, queryFn: () => subscribedIds(yt), enabled: Boolean(profile), staleTime: 10 * 60_000 }).data?.includes(channelId)
}

/** Subscribes the account to [channel] on YouTube, or ends it; the button and the side list change at once, and back when YouTube refuses. */
export function useAccountSubscription(channel: GuideChannel) {
  const yt = useYouTube()
  const client = useQueryClient()
  return useMutation({
    mutationFn: (subscribed: boolean) => setSubscribed(yt, channel.id, subscribed),
    onMutate: async (subscribed) => {
      await Promise.all([ACCOUNT_CHANNELS, SUBSCRIBED_IDS].map((queryKey) => client.cancelQueries({ queryKey })))
      const channels = client.getQueryData<GuideChannel[]>(ACCOUNT_CHANNELS)
      const ids = client.getQueryData<string[]>(SUBSCRIBED_IDS)
      const others = channels?.filter((c) => c.id !== channel.id)
      const otherIds = ids?.filter((id) => id !== channel.id)
      client.setQueryData(ACCOUNT_CHANNELS, others && (subscribed ? [channel, ...others] : others))
      client.setQueryData(SUBSCRIBED_IDS, otherIds && (subscribed ? [channel.id, ...otherIds] : otherIds))
      return { channels, ids }
    },
    onError: (_error, _subscribed, before) => {
      client.setQueryData(ACCOUNT_CHANNELS, before?.channels)
      client.setQueryData(SUBSCRIBED_IDS, before?.ids)
    },
    onSuccess: () => client.invalidateQueries({ queryKey: ['account-subscriptions'] }),
  })
}

/**
 * Whether [video] is in Watch later, and the way in and out: the signed-in account's list on
 * YouTube, the one the side list opens, else the one kept on this computer.
 */
const WATCH_LATER_IDS = ['watch-later-ids']
export function useWatchLater(video: Video) {
  const t = useT()
  const yt = useYouTube()
  const client = useQueryClient()
  const { profile, loading } = useAccount()
  const ids = useQuery({ queryKey: WATCH_LATER_IDS, queryFn: () => watchLaterIds(yt), enabled: Boolean(profile), staleTime: 10 * 60_000 }).data
  const local = useLibrary((s) => s.watchLater.some((v) => v.id === video.id))
  const saved = profile ? Boolean(ids?.includes(video.id)) : local
  const change = useMutation({
    mutationFn: async (save: boolean) => (profile ? setWatchLater(yt, video.id, save) : useLibrary.getState().toggleWatchLater(video)),
    // Shown at once, and taken back when YouTube refuses.
    onMutate: async (save) => {
      if (!profile) return
      await client.cancelQueries({ queryKey: WATCH_LATER_IDS })
      client.setQueryData<string[]>(WATCH_LATER_IDS, (old) => old && [...(save ? [video.id] : []), ...old.filter((id) => id !== video.id)])
    },
    onSuccess: (_done, save) => {
      toast(t(save ? 'savedWatchLater' : 'removedWatchLater'))
      if (profile) void client.invalidateQueries({ queryKey: ['playlist', 'WL'] })
    },
    onError: (error) => {
      toast(t('watchLaterFailed'))
      note(`Watch later refused: ${error.message}`)
      void client.invalidateQueries({ queryKey: WATCH_LATER_IDS })
    },
  })
  return { saved, toggle: () => { if (!change.isPending) change.mutate(!saved) }, busy: loading }
}
