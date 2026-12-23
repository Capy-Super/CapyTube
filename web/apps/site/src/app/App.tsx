import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { RouterProvider } from '@tanstack/react-router'
import { AnimatePresence } from 'motion/react'
import { useCallback, useState } from 'react'
import { bridgeVersion } from '../bridge'
import { InstallBridge } from '../features/onboarding'
import { Splash } from '../ui/Splash'
import { router } from './router'
import { ThemeAndLanguage } from './Theme'
import { YouTubeProvider } from '../shared/youtube'
import { isDesktop } from '../platform'

// networkMode: Windows sometimes says "offline" on a working line (VPNs, virtual adapters); ask anyway, or lists wait for ever.
const queries = new QueryClient({ defaultOptions: { queries: { retry: 1, networkMode: 'always', refetchOnReconnect: true, refetchOnWindowFocus: false, staleTime: 5 * 60_000 } } })

export function App() {
  return (
    <QueryClientProvider client={queries}>
      <ThemeAndLanguage />
      <YouTubeProvider>
        <WithBridge />
      </YouTubeProvider>
    </QueryClientProvider>
  )
}

/** The splash once per visit; then the site, or how to install the bridge when it is missing. */
function WithBridge() {
  const [splash, setSplash] = useState(() => !sessionStorage.getItem('capytube-splash'))
  // CapyTube Desktop reaches YouTube itself; the web page needs the bridge.
  const bridge = useQuery({ queryKey: ['bridge'], queryFn: () => bridgeVersion(), staleTime: Infinity, enabled: !isDesktop })
  const done = useCallback(() => {
    sessionStorage.setItem('capytube-splash', '1')
    setSplash(false)
  }, [])
  return (
    <>
      <AnimatePresence>{splash && <Splash key="splash" onDone={done} />}</AnimatePresence>
      {isDesktop || bridge.data ? <RouterProvider router={router} /> : bridge.data === null && <InstallBridge checking={bridge.isFetching} onCheck={() => void bridge.refetch()} />}
    </>
  )
}
