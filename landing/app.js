// CapyTube's site: language, the newest downloads from GitHub, the install guide tabs, and a
// little motion. No framework; the page reads fine without this file.
const REPO = 'Capy-Super/CapyTube'

/* Language: Vietnamese in the page, English in data-en / data-en-html, chosen by the browser or the button. */
const nodes = [...document.querySelectorAll('[data-en], [data-en-html], [data-en-label]')]
nodes.forEach((el) => {
  if (el.dataset.en !== undefined) el.dataset.vi = el.textContent
  if (el.dataset.enHtml !== undefined) el.dataset.viHtml = el.innerHTML
  if (el.dataset.enLabel !== undefined) el.dataset.viLabel = el.getAttribute('aria-label')
})
const viTitle = document.title
function setLanguage(lang) {
  const en = lang === 'en'
  document.documentElement.lang = lang
  nodes.forEach((el) => {
    if (el.dataset.en !== undefined) el.textContent = en ? el.dataset.en : el.dataset.vi
    if (el.dataset.enHtml !== undefined) el.innerHTML = en ? el.dataset.enHtml : el.dataset.viHtml
    if (el.dataset.enLabel !== undefined) el.setAttribute('aria-label', en ? el.dataset.enLabel : el.dataset.viLabel)
  })
  document.title = en ? 'CapyTube — YouTube the quiet way, without ads' : viTitle
  document.querySelectorAll('[data-set-lang]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.setLang === lang)))
  localStorage.setItem('capytube-site-lang', lang)
  showDownloads()
}
document.querySelectorAll('[data-set-lang]').forEach((b) => b.addEventListener('click', () => setLanguage(b.dataset.setLang)))

/* Downloads: the newest desktop installer (releases tagged desktop-v…) and Capy Manager (the
   latest v… release), read live, so the buttons never point at an old file. */
let found = {}
const mb = (bytes) => `${(bytes / 1048576).toFixed(1)} MB`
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
  const en = document.documentElement.lang === 'en'
  for (const platform of ['windows', 'android']) {
    const file = found[platform]
    if (!file) continue
    document.querySelectorAll(`[data-dl="${platform}"]`).forEach((a) => { a.href = file.url })
    const line = platform === 'windows'
      ? `${en ? 'Version' : 'Phiên bản'} ${file.version} · ${mb(file.size)}`
      : `Capy Manager · CapyTube ${file.version} · ${mb(file.size)}`
    document.querySelectorAll(`[data-meta="${platform}"], [data-version="${platform}"]`).forEach((el) => { el.textContent = line })
  }
}

/* A download starts right here (GitHub serves the file as an attachment, so the page stays);
   a card then says what to do next. */
const toast = document.querySelector('.toast')
let hide = 0
document.querySelectorAll('[data-dl]').forEach((a) => a.addEventListener('click', () => {
  const en = document.documentElement.lang === 'en'
  const windows = a.dataset.dl === 'windows'
  toast.querySelector('[data-toast-text]').textContent = windows
    ? (en ? 'Open the file when it is done. If Windows warns, press More info → Run anyway.' : 'Tải xong thì mở tệp. Nếu Windows cảnh báo, bấm Thông tin thêm → Vẫn chạy.')
    : (en ? 'Open the APK on your phone and allow the install.' : 'Mở tệp APK trên điện thoại và cho phép cài đặt.')
  toast.classList.add('show')
  const tab = document.getElementById(windows ? 'tab-windows' : 'tab-android')
  if (tab) selectTab(tab)
  clearTimeout(hide)
  hide = setTimeout(() => toast.classList.remove('show'), 12000)
}))
toast.querySelector('button').addEventListener('click', () => toast.classList.remove('show'))
toast.querySelector('a').addEventListener('click', () => toast.classList.remove('show'))

/* The visitor's own system comes first. */
const onAndroid = /android/i.test(navigator.userAgent)
const mine = onAndroid ? 'android' : /windows/i.test(navigator.userAgent) ? 'windows' : null
if (mine) {
  document.querySelector(`.platform[data-platform="${mine}"]`)?.classList.add('here')
  if (onAndroid) {
    const cta = document.querySelector('.cta')
    cta.prepend(cta.querySelector('[data-dl="android"]'))
    cta.querySelectorAll('.btn').forEach((b) => b.classList.toggle('primary', b.dataset.dl === 'android'))
    cta.querySelectorAll('.btn').forEach((b) => b.classList.toggle('ghost', b.dataset.dl !== 'android'))
  }
}

/* Guide tabs, with arrow keys as a tab list should have. */
const tabs = [...document.querySelectorAll('[role="tab"]')]
function selectTab(tab) {
  tabs.forEach((t) => {
    const on = t === tab
    t.setAttribute('aria-selected', String(on))
    t.tabIndex = on ? 0 : -1
    document.getElementById(t.getAttribute('aria-controls')).hidden = !on
  })
  document.querySelectorAll(`#${tab.getAttribute('aria-controls')} .reveal`).forEach((el) => el.classList.add('in'))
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
if (onAndroid) selectTab(tabs[1])

/* The ring of sound around the record: bars with their own beat. */
document.querySelectorAll('.ring').forEach((ring) => {
  const count = Number(ring.dataset.bars) || 64
  for (let i = 0; i < count; i++) {
    const bar = document.createElement('span')
    bar.style.transform = `rotate(${(i * 360) / count}deg)`
    bar.style.setProperty('--d', `${0.55 + ((i * 37) % 11) / 18}s`)
    bar.style.setProperty('--delay', `${-((i * 53) % 17) / 13}s`)
    ring.append(bar)
  }
})

/* The drawn player: its clock follows the 24 s loop of the seek wave, and its subtitles change. */
const clock = document.querySelector('[data-clock]')
const caption = document.querySelector('[data-captions]')
const LINES = {
  vi: ['phiên bản yên tĩnh', 'không quảng cáo', 'không đoạn tài trợ', 'chỉ còn video bạn thích'],
  en: ['the quiet way', 'no ads', 'no sponsor segments', 'just the videos you like'],
}
const started = Date.now()
const fmt = (s) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`
let line = 0
setInterval(() => {
  const loop = ((Date.now() - started) / 1000) % 24
  if (clock) clock.textContent = `${fmt(Math.floor(10 + (loop / 24) * 208))} / 3:48`
}, 250)
setInterval(() => {
  if (!caption || matchMedia('(prefers-reduced-motion: reduce)').matches) return
  caption.classList.add('swap')
  setTimeout(() => {
    line = (line + 1) % 4
    caption.textContent = LINES[document.documentElement.lang === 'en' ? 'en' : 'vi'][line]
    caption.classList.remove('swap')
  }, 350)
}, 3200)

/* Rise in as they come into view. */
const seen = new IntersectionObserver((entries) => entries.forEach((e) => {
  if (!e.isIntersecting) return
  e.target.classList.add('in')
  seen.unobserve(e.target)
}), { rootMargin: '0px 0px -8% 0px' })
document.querySelectorAll('.reveal').forEach((el) => seen.observe(el))

const saved = localStorage.getItem('capytube-site-lang')
setLanguage(saved ?? (navigator.language.toLowerCase().startsWith('vi') ? 'vi' : 'en'))
void readReleases()
