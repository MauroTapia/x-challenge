import { createContext } from 'react'
import type { SessionUser } from '../api/session/refreshCoordinator'

/** `error`: the start-up refresh could not reach the server or got a 5xx, so whether there is a session is unknown. */
export type AuthStatus = 'loading' | 'authenticated' | 'anonymous' | 'error'

export interface AuthContextValue {
  status: AuthStatus
  user: SessionUser | null
  /** Why the status is `error` (a network `TypeError` or an `ApiError`); null otherwise. */
  error: unknown
  /** Tries the start-up refresh again after an `error`. */
  retry(): void
  /** Signs this device out (and the other tabs). Rejects if the server call failed; the tab is signed out anyway. */
  logout(): Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
