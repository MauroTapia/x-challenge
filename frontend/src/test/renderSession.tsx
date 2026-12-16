import { act, screen, waitFor } from '@testing-library/react'
import type { ReactElement } from 'react'
import { useLocation, useNavigate, type NavigateFunction } from 'react-router-dom'
import { expect } from 'vitest'
import { ApiContext } from '../api/apiContext'
import { createApi, type Api } from '../api/client'
import type { AuthContextValue } from '../auth/authContext'
import { AuthProvider } from '../auth/AuthProvider'
import { useAuth } from '../auth/useAuth'
import { createAuthServer } from './authServer'
import { API } from './handlers'
import { renderWithProviders } from './render'
import { server } from './server'
import { createUsersServer, type UsersServer } from './usersServer'

/**
 * Renders `ui` as one tab of the app, over fake auth and users servers: session, router and all. `useAuth()` and the router are at
 * hand to act as the rest of the app would.
 */
export function renderSession(
  ui: ReactElement,
  {
    route = '/',
    auth = createAuthServer(),
    users = createUsersServer(auth),
    api = createApi(API, { wait: async () => undefined }),
  }: { route?: string; auth?: ReturnType<typeof createAuthServer>; users?: UsersServer; api?: Api } = {},
) {
  server.use(...users.handlers, ...auth.handlers)
  const tab = { auth, api } as {
    auth: ReturnType<typeof createAuthServer>
    api: Api
    session: AuthContextValue
    navigate: NavigateFunction
  }
  function Window() {
    tab.session = useAuth()
    tab.navigate = useNavigate()
    const { pathname, search } = useLocation()
    return <p data-testid="url">{pathname + search}</p>
  }
  const view = renderWithProviders(
    <ApiContext value={api.client}>
      <AuthProvider api={api}>
        {ui}
        <Window />
      </AuthProvider>
    </ApiContext>,
    { route },
  )
  return {
    ...view,
    tab,
    goTo: (to: string) => act(async () => void tab.navigate(to)),
    back: () => act(async () => void tab.navigate(-1)),
    expectUrl: (url: string) => waitFor(() => expect(screen.getByTestId('url').textContent).toBe(url)),
    /** The server stops accepting the session, and the next request finds out. */
    expireSession: () =>
      act(async () => {
        auth.expireAccessTokens()
        auth.state.refreshFailure = 401
        await api.client.GET('/users/me')
      }),
    /** Another tab of the same browser signs out. */
    logoutElsewhere: () =>
      act(async () => {
        const otherTab = new BroadcastChannel('auth')
        otherTab.postMessage({ type: 'logout' })
        await waitFor(() => expect(api.session.userId()).toBeNull())
        otherTab.close()
      }),
  }
}
