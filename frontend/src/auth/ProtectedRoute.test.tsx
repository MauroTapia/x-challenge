import { act, screen } from '@testing-library/react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'
import { ProtectedRoute } from './ProtectedRoute'
import { SessionGate } from './SessionGate'

const app = (
  <SessionGate>
    <Routes>
      <Route path="/login" element={<p>login form</p>} />
      <Route
        path="/u/:username"
        element={
          <ProtectedRoute>
            <p>secret profile</p>
          </ProtectedRoute>
        }
      />
    </Routes>
  </SessionGate>
)

describe('ProtectedRoute', () => {
  afterEach(() => tokenStore.set(null))

  async function signedIn() {
    const auth = createAuthServer()
    auth.signIn()
    const view = renderSession(app, { route: '/u/mauro?tab=likes', auth })
    expect(await screen.findByText('secret profile')).toBeInTheDocument()
    return view
  }

  it('renders the page for authenticated users', async () => {
    await signedIn()
  })

  it('sends a visitor to /login with the path to come back to', async () => {
    const view = renderSession(app, { route: '/u/mauro?tab=likes' })

    await view.expectUrl('/login?next=%2Fu%2Fmauro%3Ftab%3Dlikes')
    expect(screen.queryByText('secret profile')).not.toBeInTheDocument()
  })

  it('leaves no path to come back to after signing out here (007, Q8)', async () => {
    const view = await signedIn()

    await act(() => view.tab.session.logout())

    await view.expectUrl('/login')
  })

  it('nor after signing out in another tab (007, Q18)', async () => {
    const view = await signedIn()

    await view.logoutElsewhere()

    await view.expectUrl('/login')
  })
})
