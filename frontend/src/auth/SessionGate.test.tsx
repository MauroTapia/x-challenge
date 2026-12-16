import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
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
      <Route path="/register" element={<p>register form</p>} />
      <Route path="/search" element={<p>public page</p>} />
      <Route
        path="/"
        element={
          <ProtectedRoute>
            <p>private page</p>
          </ProtectedRoute>
        }
      />
    </Routes>
  </SessionGate>
)

describe('SessionGate (007, Q13, Q24)', () => {
  afterEach(() => tokenStore.set(null))

  function signedIn(route: string) {
    const auth = createAuthServer()
    auth.signIn()
    return renderSession(app, { route, auth })
  }

  describe('while the start-up has not said whether there is a session', () => {
    it.each(['/', '/search', '/login', '/register', '/nowhere'])('shows the loader on %s', async (route) => {
      const auth = createAuthServer()
      const release = auth.hold('refresh')
      renderSession(app, { route, auth })
      await release.reached

      expect(screen.getByRole('status')).toHaveTextContent('Cargando sesión')
      expect(screen.queryByText(/page|form/)).not.toBeInTheDocument()

      await act(async () => release())
      expect(screen.queryByRole('status')).not.toBeInTheDocument()
    })
  })

  describe('when the start-up could not reach the server', () => {
    function unreachable(route: string) {
      const auth = createAuthServer()
      auth.signIn()
      auth.failNext('refresh', 'network')
      return renderSession(app, { route, auth })
    }

    it.each(['/', '/search', '/nowhere'])('offers to retry on %s', async (route) => {
      unreachable(route)

      expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos conectar con el servidor')
      expect(screen.queryByText(/page/)).not.toBeInTheDocument()
    })

    it('shows the page once the retry works', async () => {
      unreachable('/search')

      await userEvent.click(await screen.findByRole('button', { name: 'Reintentar' }))

      expect(await screen.findByText('public page')).toBeInTheDocument()
    })

    it.each([
      ['/login', 'login form'],
      ['/register', 'register form'],
    ])('lets the visitor use the form on %s', async (route, form) => {
      unreachable(route)

      expect(await screen.findByText(form)).toBeInTheDocument()
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  describe('when the session expires', () => {
    it.each([
      ['protected', '/', '/login?next=%2F'],
      ['public', '/search?q=ada', '/login?next=%2Fsearch%3Fq%3Dada'],
    ])('goes to /login from a %s page, to come back to it', async (_kind, route, url) => {
      const view = signedIn(route)
      await screen.findByText(/page/)

      await view.expireSession()

      await view.expectUrl(url)
      expect(screen.getByText('login form')).toBeInTheDocument()
    })

    it('goes only once: afterwards the visitor can browse the public pages', async () => {
      const view = signedIn('/login')
      await view.goTo('/search')
      await screen.findByText('public page')
      await view.goTo('/search?page=2')
      await view.expireSession()
      await view.expectUrl('/login?next=%2Fsearch%3Fpage%3D2')

      await view.back()
      await view.expectUrl('/search')
      expect(screen.getByText('public page')).toBeInTheDocument()

      await view.goTo('/search?q=bob')
      await view.expectUrl('/search?q=bob')
    })

    it('goes again if a second session expires', async () => {
      const view = signedIn('/search')
      await screen.findByText('public page')
      await view.expireSession()
      await view.expectUrl('/login?next=%2Fsearch')
      view.tab.auth.state.refreshFailure = null
      await act(() => view.tab.session.login({ email: 'ada@example.com', password: 'correct horse' }))
      await view.goTo('/search')

      await view.expireSession()

      await view.expectUrl('/login?next=%2Fsearch')
    })
  })

  describe('after a logout', () => {
    it('stays on a public page, as a visitor, when it was in another tab', async () => {
      const view = signedIn('/search')
      await screen.findByText('public page')

      await view.logoutElsewhere()

      await view.expectUrl('/search')
      expect(screen.getByText('public page')).toBeInTheDocument()
    })
  })
})
