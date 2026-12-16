import { useQueryClient } from '@tanstack/react-query'
import { Fragment, useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { defaultApi, type Api } from '../api/client'
import { listenForLogout } from '../api/session/broadcast'
import { SessionExpiredError } from '../api/session/refreshCoordinator'
import { AuthContext, type AuthContextValue } from './authContext'

interface Props {
  /** The client and session to use; tests pass one built with their own base URL. */
  api?: Api
  children: ReactNode
}

type State = Pick<AuthContextValue, 'status' | 'user' | 'error' | 'endedBy' | 'logoutFailed'>
const LOADING: State = { status: 'loading', user: null, error: null, endedBy: null, logoutFailed: false }
const ANONYMOUS: State = { ...LOADING, status: 'anonymous' }

/**
 * Who is signed in, for the whole app (Q13, Q17, Q18). Starts `loading` and refreshes once on start-up:
 * 200 restores the session after a reload, 401 means anonymous. A network error or 5xx says nothing about the
 * session, so the status becomes `error` and the user can retry, instead of being sent to sign in with a cookie
 * that may still be valid. Afterwards it follows the session: refreshes, expiry seen by the client, logout here
 * or in another tab.
 *
 * Nothing loaded for one user outlives them (007, Q5): whenever the user changes, the query cache is emptied and the
 * pages are mounted again. Emptying it is not enough, because a mounted page would still show a late answer.
 */
export function AuthProvider({ api = defaultApi, children }: Props) {
  const [state, setState] = useState<State>(LOADING)
  const queryClient = useQueryClient()

  const restore = useCallback(() => {
    api.session.refreshOnce().catch((error: unknown) => {
      if (!(error instanceof SessionExpiredError)) {
        setState({ ...LOADING, status: 'error', error })
      }
      // SessionExpiredError: onChange has already announced anonymous
    })
  }, [api])

  useEffect(() => {
    let userId: string | null = null
    const stopFollowing = api.session.onChange((user, reason) => {
      const changed = (user?.id ?? null) !== userId
      userId = user?.id ?? null
      if (changed) queryClient.clear() // before the state: the pages it mounts must find it empty
      setState(user ? { ...LOADING, status: 'authenticated', user } : { ...ANONYMOUS, endedBy: reason })
    })
    // Through the session, not straight to the state: it also has to discard a renewal in flight (007, H2).
    const stopListening = listenForLogout(() => api.session.end('logout-elsewhere'))
    restore()
    return () => {
      stopFollowing()
      stopListening()
    }
  }, [api, queryClient, restore])

  const retry = useCallback(() => {
    setState(LOADING)
    restore()
  }, [restore])

  const logout = useCallback(async () => {
    const setFailed = (logoutFailed: boolean) => setState((state) => ({ ...state, logoutFailed }))
    try {
      await api.session.logout()
      setFailed(false)
    } catch {
      setFailed(true) // handled: the login page says so and offers to retry (007, Q16)
    }
  }, [api])

  const { login, register } = api.session
  const value = useMemo(() => ({ ...state, retry, login, register, logout }), [state, retry, login, register, logout])
  return (
    <AuthContext.Provider value={value}>
      <Fragment key={state.user?.id ?? 'anonymous'}>{children}</Fragment>
    </AuthContext.Provider>
  )
}
