import { createContext } from 'react'
import type { SessionUser } from '../api/session/refreshCoordinator'

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

export interface AuthContextValue {
  status: AuthStatus
  user: SessionUser | null
  /** Signs this device out (and the other tabs). Rejects if the server call failed; the tab is signed out anyway. */
  logout(): Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
