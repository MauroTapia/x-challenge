import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { defaultApi, type Api } from '../api/client'
import { listenForLogout } from '../api/session/broadcast'
import { logout as logoutRequest } from '../api/session/logout'
import { SessionExpiredError, type SessionUser } from '../api/session/refreshCoordinator'
import { AuthContext, type AuthStatus } from './authContext'

interface Props {
  /** The client and session to use; tests pass one built with their own base URL. */
  api?: Api
  children: ReactNode
}

type State = { status: AuthStatus; user: SessionUser | null; error: unknown }
const LOADING: State = { status: 'loading', user: null, error: null }
const ANONYMOUS: State = { status: 'anonymous', user: null, error: null }

/**
 * Who is signed in, for the whole app (Q13, Q17, Q18). Starts `loading` and refreshes once on start-up:
 * 200 restores the session after a reload, 401 means anonymous. A network error or 5xx says nothing about the
 * session, so the status becomes `error` and the user can retry, instead of being sent to sign in with a cookie
 * that may still be valid. Afterwards it follows the session: refreshes, expiry seen by the client, logout here
 * or in another tab.
 */
export function AuthProvider({ api = defaultApi, children }: Props) {
  const [state, setState] = useState<State>(LOADING)

  const restore = useCallback(() => {
    api.session.refreshOnce().catch((error: unknown) => {
      if (!(error instanceof SessionExpiredError)) {
        setState({ status: 'error', user: null, error })
      }
      // SessionExpiredError: onChange has already announced anonymous
    })
  }, [api])

  useEffect(() => {
    const stopFollowing = api.session.onChange((user) =>
      setState(user ? { status: 'authenticated', user, error: null } : ANONYMOUS),
    )
    const stopListening = listenForLogout(() => setState(ANONYMOUS))
    restore()
    return () => {
      stopFollowing()
      stopListening()
    }
  }, [api, restore])

  const retry = useCallback(() => {
    setState(LOADING)
    restore()
  }, [restore])

  const logout = useCallback(async () => {
    try {
      await logoutRequest(api.client)
    } finally {
      api.session.end('logout')
    }
  }, [api])

  const value = useMemo(() => ({ ...state, retry, logout }), [state, retry, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
