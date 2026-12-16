import { useState } from 'react'
import { TextField, type TextFieldProps } from './TextField'

/**
 * A password with a show/hide button, which takes the place of asking for it twice (007, Q19). The button is
 * `type="button"`, so it never sends the form. Its name does not change; `aria-pressed` says whether it is on.
 */
export function PasswordField(props: Omit<TextFieldProps, 'type' | 'trailing'>) {
  const [visible, setVisible] = useState(false)
  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      trailing={
        <button
          type="button"
          aria-label="Mostrar contraseña"
          aria-pressed={visible}
          onClick={() => setVisible((shown) => !shown)}
          className="rounded-lg px-3 text-sm font-semibold text-sky-800 focus-visible:outline-2 focus-visible:outline-sky-700"
        >
          {visible ? 'Ocultar' : 'Mostrar'}
        </button>
      }
    />
  )
}
