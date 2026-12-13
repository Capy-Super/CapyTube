/** A row of choices, one picked: the picked one sits on a raised pill. */
export function Segmented<T extends string>({ options, value, onChange, label }: {
  options: { value: T; label: string }[]
  value: T
  onChange(value: T): void
  label: string
}) {
  return (
    <div role="radiogroup" aria-label={label} className="inline-flex gap-0.5 rounded-[10px] bg-fill p-0.5">
      {options.map((option) => (
        <button key={option.value} role="radio" aria-checked={option.value === value} onClick={() => onChange(option.value)}
          className={`rounded-lg px-3.5 py-1 text-[13px] font-medium transition-colors ${option.value === value ? 'bg-card text-fg shadow-[0_1px_3px_rgb(0_0_0/0.12)]' : 'text-muted hover:text-fg'}`}>
          {option.label}
        </button>
      ))}
    </div>
  )
}
