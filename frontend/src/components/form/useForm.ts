import { useEffect, useRef, useState, type FormEvent } from 'react'

export type FieldErrors<V> = Partial<Record<keyof V, string>>

/** What to show when the server says no. */
export interface Failure<V> {
  fields?: FieldErrors<V>
  /** About the whole form. */
  form?: string
  /** A field to empty and go to, such as a wrong password. */
  empty?: keyof V
}

interface Options<V> {
  initial: V
  validate: (values: V) => FieldErrors<V>
  send: (values: V) => Promise<void>
  explain: (error: unknown) => Failure<V>
}

/**
 * A form with text fields (007, Q6, Q11): it is checked when it is sent. If something is wrong, every error shows, focus
 * goes to the first one, and from then on the fields that were wrong are checked as they change. While it is being sent
 * it cannot be sent again. `initial` gives the order of the fields.
 */
export function useForm<V extends Record<string, string>>({ initial, validate, send, explain }: Options<V>) {
  type Name = keyof V & string
  const [values, setValues] = useState(initial)
  const [errors, setErrors] = useState<FieldErrors<V>>({})
  const [error, setError] = useState<string>()
  const [sending, setSending] = useState(false)
  const [focus, setFocus] = useState<{ name: Name }>()
  const inputs = useRef<Partial<Record<Name, HTMLInputElement | null>>>({})
  /** The fields that were wrong the last time it was sent. */
  const watched = useRef(new Set<Name>())
  /** `sending` is only known after drawing again; two submits can come before that. */
  const busy = useRef(false)

  // After drawing, so that the error is already tied to the field when assistive technology reads it.
  useEffect(() => {
    if (focus) inputs.current[focus.name]?.focus()
  }, [focus])

  const names = Object.keys(initial) as Name[]

  function showFieldErrors(found: FieldErrors<V>) {
    const wrong = names.filter((name) => found[name])
    watched.current = new Set(wrong)
    setErrors(found)
    if (wrong[0]) setFocus({ name: wrong[0] })
    return wrong.length > 0
  }

  async function submit() {
    if (busy.current) return
    setError(undefined)
    if (showFieldErrors(validate(values))) return
    busy.current = true
    setSending(true)
    try {
      await send(values)
    } catch (reason) {
      const { fields = {}, form, empty } = explain(reason)
      setError(form)
      showFieldErrors(fields)
      if (empty) {
        setValues((current) => ({ ...current, [empty]: '' }))
        setFocus({ name: empty as Name })
      }
    } finally {
      busy.current = false
      setSending(false)
    }
  }

  return {
    sending,
    error,
    props: {
      noValidate: true, // the messages are ours, in Spanish and tied to their field
      onSubmit: (event: FormEvent) => {
        event.preventDefault()
        void submit()
      },
    },
    field: (name: Name) => ({
      name,
      value: values[name]!,
      error: errors[name],
      ref: (input: HTMLInputElement | null) => {
        inputs.current[name] = input
      },
      onChange: (value: string) => {
        // From the current values, not the drawn ones: a password manager changes several fields at the same time.
        setValues((current) => ({ ...current, [name]: value }))
        if (watched.current.has(name)) {
          const found = validate({ ...values, [name]: value })[name]
          setErrors((current) => ({ ...current, [name]: found }))
        }
      },
    }),
  }
}
