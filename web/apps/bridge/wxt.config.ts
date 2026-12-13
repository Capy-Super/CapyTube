import { defineConfig } from 'wxt'
import { SITE_ORIGINS } from '@capytube/protocol'

export default defineConfig({
  manifest: {
    name: 'CapyTube Bridge',
    description: 'Lets CapyTube Web reach YouTube from your own browser. Video comes straight from YouTube to you.',
    permissions: ['declarativeNetRequest', 'cookies', 'storage'],
    // YouTube's hosts, and the site itself: changing headers needs access to both ends.
    host_permissions: [
      '*://*.youtube.com/*', '*://*.googlevideo.com/*', '*://*.ytimg.com/*', '*://*.ggpht.com/*', '*://*.google.com/*', '*://*.googleapis.com/*',
      ...SITE_ORIGINS.map((origin) => `${origin}/*`),
    ],
    browser_specific_settings: { gecko: { id: 'bridge@capytube.app' } },
  },
})
