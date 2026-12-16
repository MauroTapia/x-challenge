import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { App } from '../App'
import { createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'

const FAILED = /No pudimos cerrar tu sesión en el servidor/

describe('SessionNotice on the sign-in page', () => {
  afterEach(() => tokenStore.set(null))

  async function signedIn(route = '/') {
    const auth = createAuthServer()
    auth.signIn()
    const view = renderSession(<App />, { route, auth })
    await screen.findByRole('main')
    return view
  }

  describe('when the server could not be told about the logout (007, Q16)', () => {
    async function failedLogout() {
      const view = await signedIn()
      view.tab.auth.failNext('logout', 503, 503, 503)
      await act(() => view.tab.session.logout())
      expect(await screen.findByRole('alert')).toHaveTextContent(FAILED)
      return view
    }
    const retry = () => userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))

    it('says so and why it matters, next to a form that works', async () => {
      const view = await failedLogout()

      expect(screen.getByRole('alert')).toHaveTextContent(/computadora es compartida/)
      await view.expectUrl('/login')
      expect(screen.getByLabelText('Email')).toBeInTheDocument()
    })

    it('goes away once a retry works', async () => {
      const view = await failedLogout()

      await retry()

      expect(screen.queryByText(FAILED)).not.toBeInTheDocument()
      expect(view.tab.auth.state.current).toBeNull()
    })

    it('says it is trying, and stays if it fails again', async () => {
      const view = await failedLogout()
      view.tab.auth.failNext('logout', 500)
      const release = view.tab.auth.hold('logout')

      await retry()
      expect(screen.getByRole('button', { name: 'Reintentando…' })).toBeDisabled()
      await act(async () => release())

      expect(await screen.findByRole('button', { name: 'Reintentar' })).toBeEnabled()
      expect(screen.getByRole('alert')).toHaveTextContent(FAILED)
    })

    it('is forgotten when someone signs in', async () => {
      const view = await failedLogout()
      await userEvent.type(screen.getByLabelText('Email'), 'bob@example.com')
      await userEvent.type(screen.getByLabelText('Contraseña'), 'battery staple')
      await userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }))
      await view.expectUrl('/')

      await act(() => view.tab.session.logout())

      await view.expectUrl('/login')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  it('says nothing after a logout that worked', async () => {
    const view = await signedIn()

    await act(() => view.tab.session.logout())

    await view.expectUrl('/login')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  describe('when the session expired (007, Q17, Q24)', () => {
    const EXPIRED = 'Tu sesión venció, volvé a entrar.'

    it.each(['/', '/u/bob?tab=likes'])('says so, and signing in goes back to %s', async (route) => {
      const view = await signedIn(route)

      await view.expireSession()

      expect(await screen.findByText(EXPIRED)).toBeInTheDocument()
      await view.expectUrl(`/login?next=${encodeURIComponent(route)}`)
      view.tab.auth.state.refreshFailure = null
      await userEvent.type(screen.getByLabelText('Email'), 'ada@example.com')
      await userEvent.type(screen.getByLabelText('Contraseña'), 'correct horse')
      await userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }))
      await view.expectUrl(route)
    })

    it('says nothing to a visitor who comes to sign in, or is sent here by a page that needs a session', async () => {
      const direct = renderSession(<App />, { route: '/login' })
      await screen.findByRole('heading', { name: 'Iniciar sesión' })
      expect(screen.queryByText(EXPIRED)).not.toBeInTheDocument()
      direct.unmount()

      const view = renderSession(<App />, { route: '/' })
      await view.expectUrl('/login?next=%2F')
      expect(screen.queryByText(EXPIRED)).not.toBeInTheDocument()
    })

    it('says nothing after signing out in another tab', async () => {
      const view = await signedIn('/')

      await view.logoutElsewhere()

      await view.expectUrl('/login')
      expect(screen.queryByText(EXPIRED)).not.toBeInTheDocument()
    })
  })
})
