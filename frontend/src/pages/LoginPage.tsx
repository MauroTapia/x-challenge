import { Link, useSearchParams } from 'react-router-dom'
import { explainLoginError } from '../auth/authErrors'
import { guestPath } from '../auth/loginPath'
import { SessionNotice } from '../auth/SessionNotice'
import { useAuth } from '../auth/useAuth'
import { validateLogin } from '../auth/validation'
import { PasswordField } from '../components/form/PasswordField'
import { TextField } from '../components/form/TextField'
import { useForm } from '../components/form/useForm'
import { formAlert, submitButton, textLink } from './formStyles'
import { GuestPage } from './GuestPage'

/** 007, US2. Once signed in, `GuestOnlyRoute` takes the user where they were going. */
export function LoginPage() {
  const { login } = useAuth()
  const [params] = useSearchParams()
  const form = useForm({
    initial: { email: '', password: '' },
    validate: validateLogin,
    send: ({ email, password }) => login({ email: email.trim(), password }),
    explain: explainLoginError,
  })

  return (
    <GuestPage
      title="Iniciar sesión"
      footer={
        <>
          ¿No tenés cuenta?{' '}
          <Link to={guestPath('/register', params)} className={textLink}>
            Crear cuenta
          </Link>
        </>
      }
    >
      <SessionNotice />
      <form {...form.props} className="space-y-4">
        {form.error && (
          <p role="alert" className={formAlert}>
            {form.error}
          </p>
        )}
        <TextField label="Email" type="email" autoComplete="email" {...form.field('email')} />
        <PasswordField label="Contraseña" autoComplete="current-password" {...form.field('password')} />
        <button type="submit" disabled={form.sending} className={submitButton}>
          {form.sending ? 'Iniciando sesión…' : 'Iniciar sesión'}
        </button>
      </form>
    </GuestPage>
  )
}
