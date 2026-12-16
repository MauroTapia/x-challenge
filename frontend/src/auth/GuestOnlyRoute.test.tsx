import { act, screen } from '@testing-library/react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'
import { GuestOnlyRoute } from './GuestOnlyRoute'
import { SessionGate } from './SessionGate'

const app = (
  <SessionGate>
    <Routes>
      <Route
        path="/login"
        element={
          <GuestOnlyRoute>
            <p>login form</p>
          </GuestOnlyRoute>
        }
      />
      <Route path="*" element={<p>page</p>} />
    </Routes>
  </SessionGate>
)
const ADA_LOGIN = { email: 'ada@example.com', password: 'correct horse' }

describe('GuestOnlyRoute (007, Q14, Q15)', () => {
  afterEach(() => tokenStore.set(null))

  function signedIn(route: string) {
    const auth = createAuthServer()
    auth.signIn()
    return renderSession(app, { route, auth })
  }

  it('shows the form to a visitor', async () => {
    const view = renderSession(app, { route: '/login?next=%2Fu%2Fada' })

    expect(await screen.findByText('login form')).toBeInTheDocument()
    await view.expectUrl('/login?next=%2Fu%2Fada')
  })

  it.each([
    ['/login', '/'],
    ['/login?next=%2Fu%2Fada%3Ftab%3Dlikes', '/u/ada?tab=likes'],
    ['/login?next=%2F%2Fevil.example', '/'],
    ['/login?next=https%3A%2F%2Fevil.example', '/'],
    ['/login?next=%2Flogin%3Fnext%3D%252Flogin', '/'],
  ])('sends someone signed in from %s to %s', async (route, url) => {
    const view = signedIn(route)

    await view.expectUrl(url)
    expect(screen.getByText('page')).toBeInTheDocument()
  })

  it('takes the place of the form in the history, also right after signing in', async () => {
    const view = renderSession(app, { route: '/search' })
    await screen.findByText('page')
    await view.goTo('/login?next=%2Fu%2Fada')

    await act(() => view.tab.session.login(ADA_LOGIN))
    await view.expectUrl('/u/ada')

    await view.back()
    await view.expectUrl('/search')
  })
})
