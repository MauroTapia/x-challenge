import { createContext } from 'react'
import type { SessionEnd, SessionUser } from '../api/session/refreshCoordinator'
import type { LoginRequest, RegisterRequest } from '../api/types'

/** `error`: the start-up refresh could not reach the server or got a 5xx, so whether there is a session is unknown. */
export type AuthStatus = 'loading' | 'authenticated' | 'anonymous' | 'error'

export interface AuthContextValue {
  status: AuthStatus
  user: SessionUser | null
  /** Why the status is `error` (a network `TypeError` or an `ApiError`); null otherwise. */
  error: unknown
  /**
   * Why the session that was open on this tab ended. Null while there is one, and if there never was: a visitor who
   * arrives without a session has nothing to be told.
   */
  endedBy: SessionEnd | null
  /** The server could not be told about the last logout: a reload might open that session again (007, Q16). */
  logoutFailed: boolean
  /** Tries the start-up refresh again after an `error`. */
  retry(): void
  /** Both reject with what the form has to show: an `ApiError`, or a network error if there was no answer. */
  login(credentials: LoginRequest): Promise<void>
  register(account: RegisterRequest): Promise<void>
  /**
   * Signs out this tab and the others at once, then the server. Never rejects: a failure is `logoutFailed`, and calling
   * it again retries.
   */
  logout(): Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
