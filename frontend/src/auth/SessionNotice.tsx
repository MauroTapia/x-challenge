import { useState } from 'react'
import { useAuth } from './useAuth'

/** On the sign-in page: what happened to the session that was open on this tab, if the user has to know. */
export function SessionNotice() {
  const { logoutFailed } = useAuth()
  return logoutFailed ? <LogoutFailed /> : null
}

/** 007, Q16. This tab is signed out, but the cookie still opens the session: it matters on a shared computer. */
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
        No pudimos cerrar tu sesión en el servidor. Si alguien recarga esta página en este navegador, podría volver a
        entrar con tu cuenta.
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
