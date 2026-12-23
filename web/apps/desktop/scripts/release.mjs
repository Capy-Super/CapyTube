// Builds CapyTube Desktop's installer, signs it for the in-app updater and (with --publish)
// puts it on GitHub:
//   - release "desktop-vX.Y.Z" with CapyTube-Desktop-X.Y.Z-setup.exe, never marked latest, so
//     Capy Manager keeps reading the APKs from the latest "vX.Y.Z" release;
//   - release "desktop-latest" (pre-release) holding latest.json, the file every installed app
//     reads to learn of a new version (see plugins.updater in src-tauri/tauri.conf.json), and
//     the same installer as CapyTube-Desktop-setup.exe, the fixed address the website links to.
// --no-build reuses the installer already built.
// The updater key and its password stay outside the repo, in CAPY_KEYS (default ~/.capytube).
// Notes come from docs/releases/desktop-vX.Y.Z.md.
import { execFileSync } from 'node:child_process'
import { copyFileSync, existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { homedir } from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const desktop = path.resolve(here, '..')
const repo = path.resolve(desktop, '../../..')
const publish = process.argv.includes('--publish')
// pnpm is a .cmd on Windows and needs a shell; gh does not, and a shell would split arguments with spaces.
const run = (cmd, args, opts = {}) => execFileSync(cmd, args, { stdio: 'inherit', cwd: desktop, shell: cmd === 'pnpm' && process.platform === 'win32', ...opts })

const { version } = JSON.parse(readFileSync(path.join(desktop, 'src-tauri/tauri.conf.json'), 'utf8'))
const tag = `desktop-v${version}`
const notesFile = path.join(repo, 'docs/releases', `${tag}.md`)
if (!existsSync(notesFile)) throw new Error(`Write ${path.relative(repo, notesFile)} first`)

const keys = process.env.CAPY_KEYS ?? path.join(homedir(), '.capytube')
const env = process.argv.includes('--no-build') ? process.env : {
  ...process.env,
  TAURI_SIGNING_PRIVATE_KEY: readFileSync(path.join(keys, 'desktop-updater.key'), 'utf8'),
  TAURI_SIGNING_PRIVATE_KEY_PASSWORD: readFileSync(path.join(keys, 'desktop-updater.password'), 'utf8').trim(),
}
if (!process.argv.includes('--no-build')) run('pnpm', ['bundle'], { env })

const nsis = path.join(desktop, 'src-tauri/target/release/bundle/nsis')
const built = path.join(nsis, `CapyTube_${version}_x64-setup.exe`)
const name = `CapyTube-Desktop-${version}-setup.exe`
const out = path.join(desktop, 'release')
mkdirSync(out, { recursive: true })
copyFileSync(built, path.join(out, name))
copyFileSync(built, path.join(out, 'CapyTube-Desktop-setup.exe'))
const url = `https://github.com/Capy-Super/CapyTube/releases/download/${tag}/${name}`
const latest = {
  version,
  // The app shows three plain lines: the opening paragraph, before any headings and lists.
  notes: readFileSync(notesFile, 'utf8').trim().split(/\r?\n\r?\n/)[0],
  pub_date: new Date().toISOString(),
  platforms: { 'windows-x86_64': { signature: readFileSync(`${built}.sig`, 'utf8').trim(), url } },
}
writeFileSync(path.join(out, 'latest.json'), JSON.stringify(latest, null, 2))
console.log(`Built ${path.join(out, name)} and latest.json for ${version}`)

if (publish) {
  const gh = (...args) => run('gh', args, { cwd: repo })
  gh('release', 'create', tag, path.join(out, name), '--title', `CapyTube Desktop ${version}`, '--notes-file', notesFile, '--latest=false')
  const feed = (() => { try { execFileSync('gh', ['release', 'view', 'desktop-latest'], { cwd: repo, stdio: 'ignore' }); return true } catch { return false } })()
  if (!feed) gh('release', 'create', 'desktop-latest', '--prerelease', '--latest=false', '--title', 'CapyTube Desktop update feed', '--notes', 'latest.json for CapyTube Desktop’s in-app updates. Download the app from the newest "CapyTube Desktop" release.')
  gh('release', 'upload', 'desktop-latest', path.join(out, 'latest.json'), path.join(out, 'CapyTube-Desktop-setup.exe'), '--clobber')
  console.log(`Published ${tag}; installed apps will offer it.`)
}
