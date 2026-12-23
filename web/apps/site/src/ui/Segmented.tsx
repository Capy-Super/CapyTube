/** A row of choices, one picked: the picked one sits on a raised pill. */
export function Segmented<T extends string>({ options, value, onChange, label }: {
  options: { value: T; label: string }[]
  /** None is picked when undefined. */
  value: T | undefined
  onChange(value: T): void
  label: string
}) {
  return (
    <div role="radiogroup" aria-label={label} className="inline-flex gap-0.5 rounded-lg bg-fill p-0.5">
      {options.map((option) => (
        <button key={option.value} role="radio" aria-checked={option.value === value} onClick={() => onChange(option.value)}
          className={`rounded-md px-3 py-1 text-[12.5px] font-medium transition-colors ${option.value === value ? 'bg-[var(--control)] text-fg shadow-[0_0_0_0.5px_var(--edge),0_1px_2px_rgb(0_0_0/0.1)]' : 'text-muted hover:text-fg'}`}>
          {option.label}
        </button>
      ))}
    </div>
  )
}
