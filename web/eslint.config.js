// Lint for CapyTube Web. Besides the usual TypeScript and React rules, "boundaries" keeps the
// architecture: who may import whom (see the plan and README).
import js from '@eslint/js'
import tseslint from 'typescript-eslint'
import reactHooks from 'eslint-plugin-react-hooks'
import boundaries from 'eslint-plugin-boundaries'

const elements = [
  { type: 'protocol', pattern: 'packages/protocol' },
  { type: 'core', pattern: 'packages/core' },
  { type: 'youtube', pattern: 'packages/youtube' },
  { type: 'minter', pattern: 'packages/minter' },
  { type: 'desktop', pattern: 'apps/desktop' },
  { type: 'bridge', pattern: 'apps/bridge' },
  { type: 'app', pattern: 'apps/site/src/app' },
  { type: 'feature', pattern: 'apps/site/src/features/*', capture: ['feature'] },
  { type: 'ui', pattern: 'apps/site/src/ui' },
  { type: 'shared', pattern: 'apps/site/src/(shared|i18n|settings|bridge|platform|library)' },
]

const may = (from, ...to) => ({ from: { element: { type: from } }, allow: { to: { element: { types: to } } } })

export default tseslint.config(
  { ignores: ['**/node_modules/**', '**/dist/**', '**/dist-desktop/**', '**/.output/**', '**/.wxt/**', '**/src-tauri/**', 'tests/**', '**/scripts/**', 'patches/**'] },
  js.configs.recommended,
  ...tseslint.configs.recommended,
  {
    files: ['**/*.{ts,tsx}'],
    plugins: { 'react-hooks': reactHooks, boundaries },
    settings: {
      'boundaries/elements': elements,
      'import/resolver': { typescript: { project: ['packages/*/tsconfig.json', 'apps/site/tsconfig.json', 'apps/bridge/tsconfig.json', 'apps/desktop/tsconfig.json'] } },
    },
    rules: {
      ...reactHooks.configs.recommended.rules,
      '@typescript-eslint/no-unused-vars': ['error', { argsIgnorePattern: '^_' }],
      'boundaries/dependencies': [2, {
        default: 'disallow',
        policies: [
          may('protocol', 'protocol'),
          may('core', 'core'),
          may('youtube', 'youtube', 'core', 'protocol'),
          may('minter', 'minter'),
          may('bridge', 'bridge', 'protocol', 'minter'),
          may('desktop', 'desktop', 'minter'),
          may('ui', 'ui', 'core', 'shared'),
          may('shared', 'shared', 'core', 'youtube', 'protocol'),
          { from: { element: { type: 'feature' } }, allow: { to: { element: { types: ['ui', 'shared', 'core', 'youtube'] } } } },
          // A feature uses its own files and the public index of others, never their insides.
          { from: { element: { type: 'feature' } }, allow: { to: { element: { type: 'feature', captured: { feature: '{{ from.element.captured.feature }}' } } } } },
          may('app', 'app', 'feature', 'ui', 'shared', 'core', 'youtube', 'protocol'),
        ],
      }],
    },
  },
  {
    // Adapted from googlevideo's example; kept close to the original to ease updates.
    files: ['packages/youtube/src/playback/ShakaPlayerAdapter.ts', 'packages/youtube/src/playback/shakaHelpers.ts'],
    rules: { '@typescript-eslint/no-explicit-any': 'off' },
  },
)
