import { screen } from '@testing-library/react'
import { Route, Routes, useLocation } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../test/render'
import { ProtectedRoute } from './ProtectedRoute'

function LoginProbe() {
  const location = useLocation()
  return <p>login, from {(location.state as { from?: string } | null)?.from}</p>
}

function renderAt(route: string, isAuthenticated: boolean) {
  return renderWithProviders(
    <Routes>
      <Route path="/login" element={<LoginProbe />} />
      <Route
        path="/u/:username"
        element={
          <ProtectedRoute isAuthenticated={isAuthenticated}>
            <p>secret profile</p>
          </ProtectedRoute>
        }
      />
    </Routes>,
    { route },
  )
}

describe('ProtectedRoute', () => {
  it('redirects anonymous visitors to /login remembering the original path', () => {
    renderAt('/u/mauro', false)

    expect(screen.getByText('login, from /u/mauro')).toBeInTheDocument()
    expect(screen.queryByText('secret profile')).not.toBeInTheDocument()
  })

  it('renders the page for authenticated users', () => {
    renderAt('/u/mauro', true)

    expect(screen.getByText('secret profile')).toBeInTheDocument()
  })
})
