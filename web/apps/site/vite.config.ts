import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// The web page is published at https://codeforfee.github.io/CapyTube/ (SITE_BASE=/CapyTube/ in CI).
// `--mode desktop` builds the same site for CapyTube Desktop (apps/desktop), on its own port.
export default defineConfig(({ mode }) => {
  const desktop = mode === 'desktop'
  return {
    base: desktop ? './' : (process.env.SITE_BASE ?? '/'),
    plugins: [react(), tailwindcss()],
    server: { port: desktop ? 5174 : 5173, strictPort: true },
    build: { target: 'es2023', chunkSizeWarningLimit: 1500, outDir: desktop ? 'dist-desktop' : 'dist' },
    // Bundled together up front: found one by one while the dev server runs, parts of googlevideo
    // would end up in different bundles that do not share state.
    optimizeDeps: {
      include: [
        'youtubei.js/web', 'googlevideo/sabr-streaming-adapter', 'googlevideo/utils', 'googlevideo/ump', 'googlevideo/protos',
        'bgutils-js/webpo', 'shaka-player/dist/shaka-player.compiled',
      ].map((dep) => `@capytube/youtube > ${dep}`),
    },
  }
})
