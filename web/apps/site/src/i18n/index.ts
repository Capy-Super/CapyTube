import { useSettings, effectiveLanguage } from '../settings/store'
import { en, type Key } from './en'
import { vi } from './vi'

const dictionaries = { en, vi } as const

export type { Key }

/** Words in the viewer's language; "{0}" in a phrase is replaced by the first argument, and so on. */
export function useT() {
  const language = effectiveLanguage(useSettings((s) => s.language))
  const words = dictionaries[language]
  return (key: Key, ...args: (string | number)[]) => args.reduce<string>((phrase, arg, i) => phrase.replace(`{${i}}`, String(arg)), words[key])
}

export function useLanguage(): 'en' | 'vi' {
  return effectiveLanguage(useSettings((s) => s.language))
}
