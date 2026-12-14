import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'

interface Props {
  isAuthenticated: boolean
  children: ReactNode
}

/** Sends anonymous visitors to /login and remembers where they wanted to go. */
export function ProtectedRoute({ isAuthenticated, children }: Props) {
  const location = useLocation()
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  return <>{children}</>
}
