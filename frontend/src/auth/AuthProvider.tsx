import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { defaultApi, type Api } from '../api/client'
import { listenForLogout } from '../api/session/broadcast'
import { logout as logoutRequest } from '../api/session/logout'
import type { SessionUser } from '../api/session/refreshCoordinator'
import { AuthContext, type AuthStatus } from './authContext'

interface Props {
  /** The client and session to use; tests pass one built with their own base URL. */
  api?: Api
  children: ReactNode
}

type State = { status: AuthStatus; user: SessionUser | null }
const ANONYMOUS: State = { status: 'anonymous', user: null }

/**
 * Who is signed in, for the whole app (Q13, Q18). Starts `loading` and refreshes once on start-up: a valid
 * refresh cookie restores the session after a reload, anything else ends anonymous. Follows the session
 * afterwards: refreshes, expiry detected by the client, logout here or in another tab.
 */
export function AuthProvider({ api = defaultApi, children }: Props) {
  const [state, setState] = useState<State>({ status: 'loading', user: null })

  useEffect(() => {
    const stopFollowing = api.session.onChange((user) => setState(user ? { status: 'authenticated', user } : ANONYMOUS))
    const stopListening = listenForLogout(() => setState(ANONYMOUS))
    api.session.refreshOnce().catch(() => {
      // 401 already announced anonymous through onChange; a network error or 5xx at start-up leaves no
      // session to show either, so the visitor gets the sign-in page instead of an endless loader.
      setState((current) => (current.status === 'loading' ? ANONYMOUS : current))
    })
    return () => {
      stopFollowing()
      stopListening()
    }
  }, [api])

  const logout = useCallback(async () => {
    try {
      await logoutRequest(api.client)
    } finally {
      api.session.expire()
    }
  }, [api])

  const value = useMemo(() => ({ ...state, logout }), [state, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
