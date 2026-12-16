import type { ReactNode } from 'react'
import { Navigate, useSearchParams } from 'react-router-dom'
import { afterSignIn } from '../api/session/afterSignIn'
import { useAuth } from './useAuth'

/**
 * For /login and /register. Someone signed in goes where `next` says, whether they have just signed in or already were
 * (007, Q14). It replaces the form in the history, so "back" does not return to it.
 */
export function GuestOnlyRoute({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  const [params] = useSearchParams()
  if (status === 'authenticated') {
    return <Navigate to={afterSignIn(params.get('next'))} replace />
  }
  return <>{children}</>
}
