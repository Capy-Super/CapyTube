import { useT } from '../../i18n'
import { Logo } from '../../ui/Logo'

const RELEASES = 'https://github.com/Capy-Super/CapyTube/releases/latest'

/** Shown when CapyTube Bridge is not in this browser: what it is, why, and how to add it. */
export function InstallBridge({ checking, onCheck }: { checking: boolean; onCheck(): void }) {
  const t = useT()
  return (
    <main className="grid min-h-dvh place-items-center p-6">
      <div className="glass-bar flex max-w-lg flex-col items-center gap-5 rounded-[32px] p-8 text-center">
        <Logo size={72} />
        <h1 className="font-display text-[28px] font-bold tracking-tight">{t('bridgeTitle')}</h1>
        <p className="text-[15px] leading-relaxed text-muted">{t('bridgeBody')}</p>
        <p className="rounded-2xl bg-accent-soft px-4 py-2 text-[13px] font-medium text-on-accent-soft">{t('bridgeWhy')}</p>
        <div className="flex flex-wrap justify-center gap-3">
          <a href={RELEASES} target="_blank" rel="noreferrer" className="press rounded-full bg-accent px-5 py-2.5 text-sm font-semibold text-white">{t('bridgeChrome')}</a>
          <a href={RELEASES} target="_blank" rel="noreferrer" className="press rounded-full bg-fill px-5 py-2.5 text-sm font-semibold">{t('bridgeFirefox')}</a>
        </div>
        <p className="text-[13px] text-muted">{t('bridgeSteps')}</p>
        <button onClick={onCheck} disabled={checking} className="press rounded-full border border-line px-5 py-2 text-sm font-semibold disabled:opacity-60">
          {checking ? t('bridgeChecking') : t('bridgeCheck')}
        </button>
      </div>
    </main>
  )
}
