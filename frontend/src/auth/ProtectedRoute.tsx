import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { loginPath } from './loginPath'
import { useAuth } from './useAuth'

/**
 * For the pages that need a session, inside `SessionGate`. A visitor goes to /login, to come back here afterwards; but
 * not after a logout, here or in another tab (007, Q8, Q18): whoever signs in next may be someone else.
 */
export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { status, endedBy } = useAuth()
  const location = useLocation()
  if (status === 'authenticated') return <>{children}</>
  const signedOut = endedBy === 'logout' || endedBy === 'logout-elsewhere'
  return <Navigate to={signedOut ? '/login' : loginPath(location)} replace />
}
