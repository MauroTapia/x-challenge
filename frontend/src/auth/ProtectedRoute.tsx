import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { formatApiError } from '../api/formatApiError'
import { useAuth } from './useAuth'

/**
 * Shows a loader while the start-up refresh decides (Q13), an error with "Reintentar" if it could not reach the
 * server (Q17), then either the page or /login with the path to come back to (`?next=`, validated with
 * safeNext by the login page).
 */
export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { status, error, retry } = useAuth()
  const location = useLocation()
  if (status === 'loading') {
    return (
      <p role="status" className="p-4 text-gray-500">
        Cargando sesión…
      </p>
    )
  }
  if (status === 'error') {
    return (
      <div role="alert" className="flex flex-col items-start gap-3 p-4">
        <p>{formatApiError(error)}</p>
        <button type="button" onClick={retry} className="rounded-full bg-sky-500 px-4 py-2 font-bold text-white">
          Reintentar
        </button>
      </div>
    )
  }
  if (status === 'anonymous') {
    const next = encodeURIComponent(location.pathname + location.search)
    return <Navigate to={`/login?next=${next}`} replace />
  }
  return <>{children}</>
}
