import { useState } from 'react'
import { useAuth } from './useAuth'

/** On the sign-in page: what happened to the session that was open on this tab, if the user has to know. */
export function SessionNotice() {
  const { endedBy, logoutFailed } = useAuth()
  if (logoutFailed) return <LogoutFailed />
  if (endedBy !== 'expired') return null // signed out on purpose, or there was no session: nothing to explain (Q17)
  return (
    <p role="status" className="rounded-lg bg-sky-50 p-3 text-sm text-sky-950">
      Tu sesión venció, volvé a entrar.
    </p>
  )
}

/** 007, Q16. The app will not open the session again, but the server still accepts its cookie until it is told. */
function LogoutFailed() {
  const { logout } = useAuth()
  const [retrying, setRetrying] = useState(false)

  async function retry() {
    setRetrying(true)
    await logout() // never rejects; if it works, this notice goes away
    setRetrying(false)
  }

  return (
    <div role="alert" className="space-y-2 rounded-lg bg-amber-50 p-3 text-sm text-amber-950">
      <p>
        No pudimos cerrar tu sesión en el servidor. Vamos a volver a intentarlo cuando se abra la app en este navegador.
        Si la computadora es compartida, reintentá antes de irte.
      </p>
      <button
        type="button"
        onClick={() => void retry()}
        disabled={retrying}
        className="font-semibold underline focus-visible:outline-2 focus-visible:outline-sky-700 disabled:opacity-60"
      >
        {retrying ? 'Reintentando…' : 'Reintentar'}
      </button>
    </div>
  )
}
