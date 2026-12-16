import { useEffect, useRef, type ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { formatApiError } from '../api/formatApiError'
import { isGuestPath } from '../api/session/afterSignIn'
import { loginPath } from './loginPath'
import { useAuth } from './useAuth'

/**
 * Around every route (007, Q13): no page is shown until the start-up says whether there is a session, so none asks for
 * its data twice, first as a visitor. If the server could not be reached it offers to retry, except where the visitor can
 * sign in or register, which is another way forward.
 */
export function SessionGate({ children }: { children: ReactNode }) {
  const { status, error, retry } = useAuth()
  const { pathname } = useLocation()
  useLoginWhenExpired()

  if (status === 'loading') {
    return (
      <p role="status" className="p-4 text-neutral-500">
        Cargando sesión…
      </p>
    )
  }
  if (status === 'error' && !isGuestPath(pathname)) {
    return (
      <div role="alert" className="flex flex-col items-start gap-3 p-4">
        <p>{formatApiError(error)}</p>
        <button type="button" onClick={retry} className="rounded-full bg-sky-700 px-4 py-2 font-bold text-white">
          Reintentar
        </button>
      </div>
    )
  }
  return <>{children}</>
}

/**
 * When the session expires, goes to /login from any page, public ones included (007, Q24; XIII.4), to come back to it.
 * Once: it is something that happened, not a state to keep away from. Otherwise "back", or opening a public page, would
 * return to /login for ever. `AuthProvider` mounts this again when the user changes, so the next session starts afresh.
 */
function useLoginWhenExpired() {
  const { endedBy } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const handled = useRef(false)

  useEffect(() => {
    if (endedBy !== 'expired' || handled.current) return
    handled.current = true
    void navigate(loginPath(location), { replace: true })
  }, [endedBy, location, navigate])
}
