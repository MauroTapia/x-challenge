import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createApi } from '../api/client'
import { tokenStore } from '../api/tokenStore'
import { createAuthServer, type AuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { AuthProvider } from './AuthProvider'
import { ProtectedRoute } from './ProtectedRoute'
import { SessionGate } from './SessionGate'
import { useAuth } from './useAuth'

function LoginProbe() {
  const location = useLocation()
  return <p>login page {location.search}</p>
}

function Profile() {
  const { user, logout } = useAuth()
  return (
    <>
      <p>profile of {user?.displayName}</p>
      <button onClick={() => void logout()}>Salir</button>
    </>
  )
}

describe('AuthProvider (Q13, Q17, Q18)', () => {
  let auth: AuthServer
  let api: ReturnType<typeof createApi>

  beforeEach(() => {
    auth = createAuthServer()
    server.use(
      ...auth.handlers,
      http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })),
    )
    api = createApi(API)
  })

  afterEach(() => tokenStore.set(null))

  function renderAt(route: string) {
    return renderWithProviders(
      <AuthProvider api={api}>
        <SessionGate>
          <Routes>
            <Route path="/login" element={<LoginProbe />} />
            <Route
              path="/u/:username"
              element={
                <ProtectedRoute>
                  <Profile />
                </ProtectedRoute>
              }
            />
          </Routes>
        </SessionGate>
      </AuthProvider>,
      { route },
    )
  }

  it('shows a loader, not the login page, while the start-up refresh is in flight', async () => {
    let answer!: () => void
    const pending = new Promise<void>((resolve) => (answer = resolve))
    server.use(
      http.post(`${API}/auth/refresh`, async () => {
        await pending
        return HttpResponse.json(
          { type: 'about:blank', title: 'Unauthorized', status: 401, requestId: 'r-1' },
          { status: 401 },
        )
      }),
    )

    renderAt('/u/ada')

    expect(screen.getByRole('status')).toHaveTextContent('Cargando sesión')
    expect(screen.queryByText(/login page/)).not.toBeInTheDocument()
    expect(screen.queryByText(/profile of/)).not.toBeInTheDocument()
    answer()
    expect(await screen.findByText(/login page/)).toBeInTheDocument()
  })

  it('restores the session on start-up when the refresh cookie is still valid', async () => {
    auth.signIn()

    renderAt('/u/ada')

    expect(await screen.findByText('profile of Ada Lovelace')).toBeInTheDocument()
    expect(auth.state.refreshCalls).toBe(1)
  })

  it('becomes anonymous on a 401 and sends the visitor to /login with the path to come back to', async () => {
    renderAt('/u/ada?tab=likes')

    expect(await screen.findByText('login page ?next=%2Fu%2Fada%3Ftab%3Dlikes')).toBeInTheDocument()
  })

  it('signs the tab out at once when another tab logs out', async () => {
    auth.signIn()
    renderAt('/u/ada')
    await screen.findByText('profile of Ada Lovelace')

    const otherTab = new BroadcastChannel('auth')
    const delivered = new Promise<void>((resolve) => {
      const probe = new BroadcastChannel('auth')
      probe.onmessage = () => {
        probe.close()
        resolve()
      }
    })
    await act(async () => {
      otherTab.postMessage({ type: 'logout' })
      otherTab.close()
      await delivered
    })

    expect(await screen.findByText(/login page/)).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })

  it('signs out through useAuth().logout', async () => {
    auth.signIn()
    renderAt('/u/ada')
    await screen.findByText('profile of Ada Lovelace')

    await userEvent.click(screen.getByRole('button', { name: 'Salir' }))

    expect(await screen.findByText(/login page/)).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })

  it('sends the user to /login when the session expires while using the app', async () => {
    auth.signIn()
    renderAt('/u/ada')
    await screen.findByText('profile of Ada Lovelace')
    auth.expireAccessTokens()
    auth.state.refreshFailure = 401

    await act(async () => {
      await api.client.GET('/users/me')
    })

    expect(await screen.findByText('login page ?next=%2Fu%2Fada')).toBeInTheDocument()
  })

  it('shows an error with a retry button, not the login page, when the start-up refresh cannot reach the server', async () => {
    auth.signIn()
    auth.state.refreshFailure = 'network'

    renderAt('/u/ada')

    expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos conectar con el servidor')
    expect(screen.queryByText(/login page/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument()
  })

  it('shows the request id of a 5xx on start-up', async () => {
    auth.signIn()
    auth.state.refreshFailure = 503

    renderAt('/u/ada')

    expect(await screen.findByRole('alert')).toHaveTextContent('(id: req-503-refresh)')
  })

  it('restores the session when the retry succeeds', async () => {
    auth.signIn()
    auth.state.refreshFailure = 'network'
    renderAt('/u/ada')
    await screen.findByRole('alert')

    auth.state.refreshFailure = null
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))

    expect(await screen.findByText('profile of Ada Lovelace')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('goes to the login page when the retry finds the session gone', async () => {
    auth.signIn()
    auth.state.refreshFailure = 503
    renderAt('/u/ada')
    await screen.findByRole('alert')

    auth.state.refreshFailure = 401
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))

    expect(await screen.findByText(/login page/)).toBeInTheDocument()
  })

  it('shows a readable message when a proxy answers the start-up refresh with an HTML 5xx', async () => {
    server.use(
      http.post(
        `${API}/auth/refresh`,
        () =>
          new HttpResponse('<html><body>504 Gateway Time-out</body></html>', {
            status: 504,
            headers: { 'Content-Type': 'text/html' },
          }),
      ),
    )

    renderAt('/u/ada')

    expect(await screen.findByRole('alert')).toHaveTextContent('Algo salió mal')
  })

  it('offers to retry when the server accepts the start-up refresh and never answers (007, Q23)', async () => {
    server.use(http.post(`${API}/auth/refresh`, () => new Promise<never>(() => {})))
    api = createApi(API, { timeoutMs: 20 })

    renderAt('/u/ada')

    expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos conectar con el servidor')
    expect(screen.getByRole('button', { name: 'Reintentar' })).toBeInTheDocument()
  })
})
