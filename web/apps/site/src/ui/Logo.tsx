/** CapyTube's mark, the same drawing as the app icon (public/logo.svg). */
export function Logo({ size = 36, spinning = false }: { size?: number; spinning?: boolean }) {
  return (
    <img src={`${import.meta.env.BASE_URL}logo.svg`} width={size} height={size} alt="" draggable={false}
      className={`rounded-[28%] shadow-soft transition-transform duration-500 ${spinning ? 'animate-[nod_0.5s_ease-in-out_infinite_alternate]' : ''}`} />
  )
}
