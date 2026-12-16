import { useId, type ReactNode, type Ref } from 'react'

export interface TextFieldProps {
  label: string
  name: string
  value: string
  onChange: (value: string) => void
  type?: 'text' | 'email' | 'password'
  autoComplete?: string
  /** What the field accepts, always visible. */
  hint?: string
  error?: string
  ref?: Ref<HTMLInputElement>
  /** Inside the box, at the end. */
  trailing?: ReactNode
}

/** An input with its label, and its error and hint tied to it, so assistive technology reads them together (007, Q6). */
export function TextField({
  label,
  name,
  value,
  onChange,
  type = 'text',
  autoComplete,
  hint,
  error,
  ref,
  trailing,
}: TextFieldProps) {
  const id = useId()
  if (hint && error?.startsWith(hint)) hint = undefined // the error already says it
  const errorId = `${id}-error`
  const hintId = `${id}-hint`
  const describedBy = [error && errorId, hint && hintId].filter(Boolean).join(' ') || undefined
  const border = error ? 'border-red-700' : 'border-neutral-500'
  return (
    <div className="space-y-1">
      <label htmlFor={id} className="block text-sm font-semibold">
        {label}
      </label>
      <div className={`flex rounded-lg border bg-white focus-within:ring-2 focus-within:ring-sky-700 ${border}`}>
        <input
          ref={ref}
          id={id}
          name={name}
          type={type}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          autoComplete={autoComplete}
          autoCapitalize="none"
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
          className="min-w-0 flex-1 rounded-lg px-3 py-2 outline-none"
        />
        {trailing}
      </div>
      {error && (
        <p id={errorId} className="text-sm text-red-700">
          {error}
        </p>
      )}
      {hint && (
        <p id={hintId} className="text-sm text-neutral-600">
          {hint}
        </p>
      )}
    </div>
  )
}
