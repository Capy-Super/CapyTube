import { defineConfig } from 'vite'

// The script the app puts into its hidden youtube.com window: one file, no imports, included in
// the Rust binary (src-tauri/src/lib.rs).
export default defineConfig({
  build: {
    target: 'es2023',
    outDir: 'src-tauri/minter',
    emptyOutDir: true,
    lib: { entry: 'minter/main.ts', formats: ['iife'], name: 'CapyMinter', fileName: () => 'minter.js' },
  },
})
