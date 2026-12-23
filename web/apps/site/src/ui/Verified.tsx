import { useT } from '../i18n'
import { Icon } from './Icon'

/** The tick beside a channel YouTube has verified. */
export function Verified({ size = 13 }: { size?: number }) {
  const t = useT()
  return (
    <span role="img" aria-label={t('verified')} title={t('verified')} style={{ width: size, height: size }} className="inline-grid shrink-0 place-items-center rounded-full bg-muted text-bg">
      <Icon name="check" size={size * 0.72} strokeWidth={3.4} />
    </span>
  )
}
