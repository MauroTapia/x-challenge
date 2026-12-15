import { screen } from '@testing-library/react'
import { Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { createApi } from '../api/client'
import { tokenStore } from '../api/tokenStore'
import { createAuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { AuthProvider } from './AuthProvider'
import { ProtectedRoute } from './ProtectedRoute'

function LoginProbe() {
  const location = useLocation()
  return <p>login, next {new URLSearchParams(location.search).get('next')}</p>
}

function renderAt(route: string) {
  return renderWithProviders(
    <AuthProvider api={createApi(API)}>
      <Routes>
        <Route path="/login" element={<LoginProbe />} />
        <Route
          path="/u/:username"
          element={
            <ProtectedRoute>
              <p>secret profile</p>
            </ProtectedRoute>
          }
        />
      </Routes>
    </AuthProvider>,
    { route },
  )
}

describe('ProtectedRoute', () => {
  afterEach(() => tokenStore.set(null))

  it('redirects anonymous visitors to /login with the original path in next', async () => {
    renderAt('/u/mauro')

    expect(await screen.findByText('login, next /u/mauro')).toBeInTheDocument()
    expect(screen.queryByText('secret profile')).not.toBeInTheDocument()
  })

  it('renders the page for authenticated users', async () => {
    const auth = createAuthServer()
    server.use(...auth.handlers)
    auth.signIn()

    renderAt('/u/mauro')

    expect(await screen.findByText('secret profile')).toBeInTheDocument()
  })
})
