import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { explainRegisterError } from '../auth/authErrors'
import { FIELD_RULES } from '../auth/fieldRules'
import { guestPath } from '../auth/loginPath'
import { useAuth } from '../auth/useAuth'
import { validateRegister } from '../auth/validation'
import { PasswordField } from '../components/form/PasswordField'
import { TextField } from '../components/form/TextField'
import { useForm } from '../components/form/useForm'
import { formAlert, submitButton, textLink } from './formStyles'
import { GuestPage } from './GuestPage'

/** 007, US1. Once the account exists the visitor is signed in, and `GuestOnlyRoute` takes them where they were going. */
export function RegisterPage() {
  const { register } = useAuth()
  const [params] = useSearchParams()
  const [maybeCreated, setMaybeCreated] = useState(false)
  const loginPath = guestPath('/login', params)

  const form = useForm({
    initial: { email: '', username: '', displayName: '', password: '' },
    validate: validateRegister,
    send: ({ email, displayName, ...rest }) =>
      register({ ...rest, email: email.trim(), displayName: displayName.trim() }),
    explain: (error) => {
      const failure = explainRegisterError(error)
      setMaybeCreated(failure.maybeCreated ?? false)
      return failure
    },
  })

  return (
    <GuestPage
      title="Crear cuenta"
      footer={
        <>
          ¿Ya tenés cuenta?{' '}
          <Link to={loginPath} className={textLink}>
            Iniciar sesión
          </Link>
        </>
      }
    >
      <form {...form.props} className="space-y-4">
        {form.error && (
          <div role="alert" className={formAlert}>
            {form.error}{' '}
            {maybeCreated && (
              <Link to={loginPath} className={textLink}>
                Iniciar sesión
              </Link>
            )}
          </div>
        )}
        <TextField label="Email" type="email" autoComplete="email" {...form.field('email')} />
        <TextField label="Usuario" autoComplete="username" hint={FIELD_RULES.username} {...form.field('username')} />
        <TextField label="Nombre" autoComplete="name" {...form.field('displayName')} />
        <PasswordField
          label="Contraseña"
          autoComplete="new-password"
          hint="Al menos 8 caracteres"
          {...form.field('password')}
        />
        <button type="submit" disabled={form.sending} className={submitButton}>
          {form.sending ? 'Creando cuenta…' : 'Crear cuenta'}
        </button>
      </form>
    </GuestPage>
  )
}
