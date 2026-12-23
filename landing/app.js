// CapyTube's site: language, time of day, the newest downloads and release notes, the install
// guide's tabs, and motion. The 3D pool is in scene.js. The page reads fine without this file.
const REPO = 'Capy-Super/CapyTube'
const $ = (s) => document.querySelector(s)
const $$ = (s) => [...document.querySelectorAll(s)]
const root = document.documentElement
const calm = matchMedia('(prefers-reduced-motion: reduce)').matches
const english = () => root.lang === 'en'

/* The drawn window: made-up videos, so nobody's own are shown. */
const CARDS = [
  ['Mưa trên mái tôn, 3 tiếng để ngủ', 'Rain on a tin roof, 3 hours to sleep', 'Bếp Mưa', '3:02:11', '#35506b', '#8fa9b5', '#dfe8ea', '#2b4457', '#1a2c3a', '16%', '16%'],
  ['Đạp xe quanh hồ lúc 5 giờ sáng', 'Cycling round the lake at 5 in the morning', 'Phin Chậm', '18:40', '#f6a56b', '#ffe0ad', '#fff6dc', '#c4694b', '#6a3b3d', '30%', '26%'],
  ['Trồng quýt trong chậu, từ hạt đến quả', 'Tangerines in a pot, from seed to fruit', 'Vườn Quýt', '12:25', '#8fd0c4', '#e9f6d8', '#ff9544', '#4c9a76', '#256350', '58%', '18%'],
  ['Chuyến tàu đêm qua đèo', 'The night train over the pass', 'Tàu Đêm', '42:07', '#131f45', '#4b4f8f', '#fff3cf', '#262a5a', '#12163a', '22%', '18%'],
  ['Phở nấu chậm một ngày', 'Pho, cooked slowly for a day', 'Bếp Mưa', '24:18', '#f3c667', '#fbeab9', '#e8643b', '#b9803a', '#74481f', '62%', '30%'],
  ['Gảy guitar bên suối nước nóng', 'Guitar beside a hot spring', 'Vườn Quýt', '8:51', '#e88d8d', '#ffd9c7', '#fff1df', '#8f4f6b', '#4b2c4f', '40%', '20%'],
]
const grid = $('.w-grid')
if (grid) for (const [vi, en, by, time, a, b, sun, h, h2, sx, sy] of CARDS) {
  const card = document.createElement('div'); card.className = 'w-card'
  card.innerHTML = '<span class="thumb"><i></i><i></i><em></em><u></u></span><b></b><small></small>'
  for (const [k, v] of Object.entries({ a, b, sun, h, h2, sx, sy })) card.firstChild.style.setProperty(`--${k}`, v)
  card.querySelector('em').textContent = time; card.querySelector('b').textContent = vi; card.querySelector('b').dataset.en = en; card.querySelector('small').textContent = by
  grid.append(card)
}

/* Language: Vietnamese in the page, English in data-en / data-en-html, chosen by the browser or the button. */
const nodes = $$('[data-en], [data-en-html], [data-en-label]')
nodes.forEach((el) => {
  if (el.dataset.en !== undefined) el.dataset.vi = el.textContent
  if (el.dataset.enHtml !== undefined) el.dataset.viHtml = el.innerHTML
  if (el.dataset.enLabel !== undefined) el.dataset.viLabel = el.getAttribute('aria-label')
})
const title = { vi: document.title, en: document.body.classList.contains('log-page') ? 'CapyTube · changelog' : 'CapyTube · YouTube the quiet way, without ads' }
function setLanguage(lang) {
  root.lang = lang
  const en = lang === 'en'
  nodes.forEach((el) => {
    if (el.dataset.en !== undefined) el.textContent = en ? el.dataset.en : el.dataset.vi
    if (el.dataset.enHtml !== undefined) el.innerHTML = en ? el.dataset.enHtml : el.dataset.viHtml
    if (el.dataset.enLabel !== undefined) el.setAttribute('aria-label', en ? el.dataset.enLabel : el.dataset.viLabel)
  })
  document.title = title[lang]
  $$('[data-set-lang]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.setLang === lang)))
  showDownloads()
  showLog()
}
$$('[data-set-lang]').forEach((b) => b.addEventListener('click', () => { localStorage.setItem('capytube-site-lang', b.dataset.setLang); setLanguage(b.dataset.setLang) }))

/* Downloads: the newest desktop installer (releases tagged desktop-v…) and Capy Manager (the
   latest v… release), read live, so the buttons never point at an old file. */
let found = {}
const mb = (bytes) => `${(bytes / 1048576).toFixed(1).replace('.', english() ? '.' : ',')} MB`
async function readReleases() {
  try {
    const answer = await fetch(`https://api.github.com/repos/${REPO}/releases?per_page=40`, { headers: { Accept: 'application/vnd.github+json' } })
    if (!answer.ok) return
    const list = (await answer.json()).filter((r) => !r.draft)
    const desktop = list.find((r) => r.tag_name.startsWith('desktop-v'))
    const android = list.find((r) => !r.prerelease && /^v\d/.test(r.tag_name))
    const exe = desktop?.assets.find((a) => a.name.endsWith('.exe'))
    const apk = android?.assets.find((a) => /^CapyManager-.*\.apk$/.test(a.name))
    found = {
      windows: exe && { url: exe.browser_download_url, version: desktop.tag_name.replace('desktop-v', ''), size: exe.size },
      android: apk && { url: apk.browser_download_url, version: android.tag_name.replace(/^v/, ''), size: apk.size },
    }
    showDownloads()
  } catch { /* offline or rate-limited: the buttons keep pointing at the releases page */ }
}
function showDownloads() {
  for (const platform of ['windows', 'android']) {
    const file = found[platform]
    if (!file) continue
    $$(`[data-dl="${platform}"]`).forEach((a) => { a.href = file.url })
    $$(`[data-meta="${platform}"]`).forEach((el) => { el.textContent = `${english() ? 'Version' : 'Bản'} ${file.version} · ${mb(file.size)}` })
  }
}

/* The changelog, made from docs/releases when the site is published (.github/scripts/changelog.mjs). */
let releases = [], only = ''
const escape = (s) => s.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c])
const words = (s) => escape(s).replace(/\*\*(.+?)\*\*/g, '<b>$1</b>').replace(/`(.+?)`/g, '<code>$1</code>')
/** The little Markdown release notes use: paragraphs, lists, bold, and headings (a bold line, or one before a list). */
function notes(text) {
  let html = '', list = false
  const lines = text.split('\n').map((l) => l.trim()).filter(Boolean)
  lines.forEach((line, i) => {
    const item = /^[-*] (.*)/.exec(line)
    if (Boolean(item) !== list) { html += item ? '<ul>' : '</ul>'; list = Boolean(item) }
    if (item) html += `<li>${words(item[1])}</li>`
    else if (i && /^[-*] /.test(lines[i + 1] ?? '') && line.length < 60) html += `<h4>${words(line.replace(/^#+ |\*\*|:$/g, ''))}</h4>`
    else html += `<p>${words(line)}</p>`
  })
  return html + (list ? '</ul>' : '')
}
function showLog() {
  const box = $('#log'), en = english()
  if (!box || !releases.length) return
  const day = new Intl.DateTimeFormat(en ? 'en-GB' : 'vi-VN', { day: 'numeric', month: 'long', year: 'numeric' })
  box.innerHTML = releases.filter((r) => !only || r.platform === only).map((r) => `<article class="entry" id="${r.tag}">
    <div class="entry-meta"><h2><a href="#${r.tag}">${r.version}</a></h2>
      <p><b class="${r.platform}">${r.platform === 'windows' ? 'Windows' : 'Android'}</b> · <time datetime="${r.date}">${day.format(new Date(r.date))}</time></p>
      <p><a href="https://github.com/${REPO}/releases/tag/${r.tag}">${en ? 'On GitHub' : 'Xem trên GitHub'}</a></p></div>
    <div class="entry-body">${notes((en && r.en) || r.vi)}</div></article>`).join('')
}
async function readLog() {
  if (!$('#log')) return
  try {
    const answer = await fetch('changelog.json')
    if (!answer.ok) return
    releases = await answer.json()
    showLog()
    // A link to one release: it was not there yet when the page opened.
    if (location.hash.length > 1) document.getElementById(location.hash.slice(1))?.scrollIntoView()
  } catch { /* the link to GitHub stays */ }
}
$$('[data-only]').forEach((b) => b.addEventListener('click', () => { only = b.dataset.only; $$('[data-only]').forEach((x) => x.setAttribute('aria-pressed', String(x === b))); showLog() }))

/* A download starts right here (GitHub serves the file as an attachment, so the page stays);
   a card then says what to do next. */
const toast = $('.toast')
let hide = 0
if (toast) {
  $$('[data-dl]').forEach((a) => a.addEventListener('click', () => {
    const en = english(), windows = a.dataset.dl === 'windows'
    toast.querySelector('[data-toast-text]').textContent = windows
      ? (en ? 'Open the file when it is done. If Windows warns, press More info → Run anyway.' : 'Tải xong thì mở tệp. Nếu Windows cảnh báo, bấm Thông tin thêm → Vẫn chạy.')
      : (en ? 'Open the APK on your phone and allow the install.' : 'Mở tệp APK trên điện thoại và cho phép cài đặt.')
    toast.classList.add('show')
    selectTab($(windows ? '#tab-windows' : '#tab-android'))
    clearTimeout(hide)
    hide = setTimeout(() => toast.classList.remove('show'), 12000)
  }))
  toast.querySelectorAll('button, a').forEach((x) => x.addEventListener('click', () => toast.classList.remove('show')))
}

/* Guide tabs, with arrow keys as a tab list should have. */
const tabs = $$('[role="tab"]')
function selectTab(tab) {
  tabs.forEach((t) => {
    const on = t === tab
    t.setAttribute('aria-selected', String(on))
    t.tabIndex = on ? 0 : -1
    document.getElementById(t.getAttribute('aria-controls')).hidden = !on
  })
}
tabs.forEach((tab, i) => {
  tab.addEventListener('click', () => selectTab(tab))
  tab.addEventListener('keydown', (e) => {
    const step = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0
    if (!step) return
    const next = tabs[(i + step + tabs.length) % tabs.length]
    selectTab(next)
    next.focus()
  })
})
/* On an Android phone, Android comes first. */
if (tabs.length && /android/i.test(navigator.userAgent)) {
  selectTab(tabs[1])
  const phone = $('.cta [data-dl="android"]')
  phone.parentElement.prepend(phone)
  $$('.cta .btn').forEach((b) => b.classList.toggle('main', b === phone))
  $('.tickets').prepend($('.ticket.green'))
}

/* The time of day: it moves the sun in the pool, and past sunset the page goes dark with it. */
const slider = $('.seek input')
let pool
function setTime(t) {
  const minutes = Math.round((5 + t * 19) * 60)
  $('[data-now]').textContent = `${String(Math.floor(minutes / 60) % 24).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`
  slider.parentElement.style.setProperty('--t', t)
  slider.setAttribute('aria-valuetext', $('[data-now]').textContent)
  root.dataset.theme = t > 0.79 ? 'dark' : 'light'
  pool?.time(t)
}
if (slider) {
  if (root.dataset.theme === 'dark') slider.value = 930
  setTime(slider.value / 1000)
  slider.addEventListener('input', () => setTime(slider.value / 1000))
  import('./scene.js').then(({ start }) => {
    pool = start($('.pool canvas'), { reduced: calm, time: slider.value / 1000 })
    root.classList.add('live')
    const dive = () => pool.dive(Math.min(1, Math.max(0, (scrollY / innerHeight - 0.12) / 0.72)))
    dive()
    addEventListener('scroll', dive, { passive: true })
    if (calm) return
    const area = $('.pool')
    area.addEventListener('pointermove', (e) => { area.style.cursor = pool.move(e) && !e.target.closest('a, input') ? 'pointer' : '' }, { passive: true })
    area.addEventListener('click', (e) => { if (!e.target.closest('a, button, input')) pool.press(e) })
  }).catch(() => root.classList.add('still')) // no WebGL: a still picture
}

/* The record: its sound stands round it; press to stop. */
$$('.ring').forEach((ring) => {
  const count = Number(ring.dataset.bars)
  for (let i = 0; i < count; i++) {
    const bar = document.createElement('span')
    bar.style.setProperty('--at', `${(i * 360) / count}deg`)
    bar.style.setProperty('--d', `${0.45 + ((i * 37) % 11) / 20}s`)
    bar.style.setProperty('--delay', `${-((i * 53) % 17) / 13}s`)
    ring.append(bar)
  }
  new ResizeObserver(() => ring.style.setProperty('--r', `${ring.clientWidth * 0.475}px`)).observe(ring)
})
$('.deck')?.addEventListener('click', (e) => { const b = e.currentTarget; b.setAttribute('aria-pressed', String(b.getAttribute('aria-pressed') !== 'true')) })

/* What lies on the page leans toward the pointer. */
if (!calm && matchMedia('(hover: hover)').matches) for (const [selector, most] of [['.ticket', 9], ['.deck', 14]]) {
  $$(selector).forEach((el) => {
    el.addEventListener('pointermove', (e) => {
      const r = el.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, y = (e.clientY - r.top) / r.height
      for (const [k, v] of Object.entries({ rx: (x - 0.5) * 2 * most, ry: (0.5 - y) * 2 * most, gx: `${x * 100}%`, gy: `${y * 100}%` })) el.style.setProperty(`--${k}`, v)
    })
    el.addEventListener('pointerleave', () => ['rx', 'ry', 'gx', 'gy'].forEach((k) => el.style.removeProperty(`--${k}`)))
  })
}

/* Come up as they are scrolled to. */
const seenOnce = new IntersectionObserver((entries) => entries.forEach((e) => {
  if (!e.isIntersecting) return
  e.target.classList.add('in')
  seenOnce.unobserve(e.target)
}), { rootMargin: '0px 0px -12% 0px' })
$$('.app h2, .app .aside, .feat h3, .feat p, .download h2, .tickets, .guide-head, .steps li, .faq h2, details').forEach((el) => el.classList.add('reveal'))
$$('.reveal, .gone li').forEach((el) => seenOnce.observe(el))

setLanguage(localStorage.getItem('capytube-site-lang') ?? (navigator.language.toLowerCase().startsWith('vi') ? 'vi' : 'en'))
void readReleases()
void readLog()
