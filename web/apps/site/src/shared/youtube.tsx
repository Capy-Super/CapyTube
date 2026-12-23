import { createContext, useContext, useEffect, useMemo, type ReactNode } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { YouTube, profile } from '@capytube/youtube'
import { account, transport } from '../platform'
import { useLanguage } from '../i18n'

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
