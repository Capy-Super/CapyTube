import { useEffect } from 'react'
import { useSettings } from '../settings/store'
import { useLanguage } from '../i18n'

/** Puts the chosen theme and language on <html>, following the system when on "auto". */
export function ThemeAndLanguage() {
  const theme = useSettings((s) => s.theme)
  const black = useSettings((s) => s.pureBlack)
  useEffect(() => void (document.documentElement.toggleAttribute('data-black', black)), [black])
  const language = useLanguage()
  useEffect(() => {
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const apply = () => (document.documentElement.dataset.theme = theme === 'auto' ? (media.matches ? 'dark' : 'light') : theme)
    apply()
    media.addEventListener('change', apply)
    return () => media.removeEventListener('change', apply)
  }, [theme])
  useEffect(() => void (document.documentElement.lang = language), [language])
  return null
}
