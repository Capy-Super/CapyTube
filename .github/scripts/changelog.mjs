// Writes landing/changelog.json, what the website's changelog shows, from docs/releases/*.md:
// Vietnamese, then "---", then English. A release's date is the day its notes were committed.
// Run by .github/workflows/pages.yml; run it by hand to look at the site on your own computer.
import { execFileSync } from 'node:child_process'
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const releases = readdirSync(path.join(repo, 'docs/releases')).filter((f) => /^(desktop-)?v\d.*\.md$/.test(f)).map((file) => {
  const tag = file.slice(0, -3)
  const [vi, en] = readFileSync(path.join(repo, 'docs/releases', file), 'utf8').replaceAll('\r\n', '\n').split(/\n---\n/).map((s) => s.trim())
  const date = execFileSync('git', ['log', '--diff-filter=A', '--format=%aI', '-1', '--', `docs/releases/${file}`], { cwd: repo, encoding: 'utf8' }).trim()
  return { tag, platform: tag.startsWith('desktop-') ? 'windows' : 'android', version: tag.replace(/^(desktop-)?v/, ''), date: date || new Date().toISOString(), vi, en }
})
releases.sort((a, b) => new Date(b.date) - new Date(a.date))
if (!releases.length) throw new Error('No release notes found')
writeFileSync(path.join(repo, 'landing/changelog.json'), JSON.stringify(releases))
console.log(`${releases.length} releases, newest ${releases[0].tag}`)
