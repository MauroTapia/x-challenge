import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from './api/tokenStore'
import { App } from './App'
import { createAuthServer } from './test/authServer'
import { renderSession } from './test/renderSession'

/** The whole app, as one tab. Both the phone bar and the sidebar exist in jsdom: these tests use the sidebar. */
describe('App', () => {
  afterEach(() => tokenStore.set(null))

  const heading = (name: string) => screen.findByRole('heading', { name })
  const sidebar = () => within(screen.getByRole('complementary'))

  function asAda(route = '/') {
    const auth = createAuthServer()
    auth.signIn()
    return renderSession(<App />, { route, auth })
  }

  async function signIn(email: string, password: string) {
    await heading('Iniciar sesión')
    await userEvent.type(screen.getByLabelText('Email'), email)
    await userEvent.type(screen.getByLabelText('Contraseña'), password)
    await userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }))
  }

  async function signOut() {
    await userEvent.click(sidebar().getByRole('button', { name: /@/ }))
    await userEvent.click(sidebar().getByRole('button', { name: 'Cerrar sesión' }))
  }

  describe('signed in (007, US3)', () => {
    it('moves between the sections, each with its title', async () => {
      const view = asAda()
      await heading('Inicio')
      expect(document.title).toBe('Inicio · x-challenge')

      await userEvent.click(sidebar().getByRole('link', { name: 'Buscar' }))
      await view.expectUrl('/search')
      expect(document.title).toBe('Buscar · x-challenge')

      await userEvent.click(sidebar().getByRole('link', { name: 'Perfil' }))
      await view.expectUrl('/u/ada')
      expect(document.title).toBe('@ada · x-challenge')
    })

    it('leaves nothing of Ada for Bob, who signs in after her', async () => {
      const view = asAda()
      await heading('Inicio')

      await signOut()
      await view.expectUrl('/login')
      expect(screen.queryByText(/ada/i)).not.toBeInTheDocument()
      await signIn('bob@example.com', 'battery staple')

      await heading('Inicio')
      expect(sidebar().getByRole('button', { name: /Bob Kahn/ })).toBeInTheDocument()
      expect(sidebar().getByRole('link', { name: 'Perfil' })).toHaveAttribute('href', '/u/bob')
      expect(screen.queryByText(/ada/i)).not.toBeInTheDocument()
    })

    it('goes to /login with nowhere to come back to when another tab signs out', async () => {
      const view = asAda('/')
      await heading('Inicio')

      await view.logoutElsewhere()

      await view.expectUrl('/login')
      expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    })
  })

  describe('without a session (007, US4)', () => {
    it.each([
      ['/search?q=ada', 'Buscar', 'Buscar'],
      ['/u/ada', 'Perfil', '@ada'],
    ])('shows %s, with only what a visitor can do', async (route, title, documentTitle) => {
      const view = renderSession(<App />, { route })

      await heading(title)
      await view.expectUrl(route)
      expect(document.title).toBe(`${documentTitle} · x-challenge`)
      expect(
        sidebar()
          .getAllByRole('link')
          .map((link) => link.textContent),
      ).toEqual(['Buscar', 'Iniciar sesión', 'Crear cuenta'])
      expect(screen.queryByRole('button')).not.toBeInTheDocument()
    })

    it('comes back to the page after signing in from it', async () => {
      const view = renderSession(<App />, { route: '/u/ada?tab=likes' })
      await heading('Perfil')

      await userEvent.click(sidebar().getByRole('link', { name: 'Iniciar sesión' }))
      await signIn('bob@example.com', 'battery staple')

      await view.expectUrl('/u/ada?tab=likes')
      expect(sidebar().getByRole('button', { name: /Bob Kahn/ })).toBeInTheDocument()
    })

    it('goes to register keeping the page to come back to', async () => {
      const view = renderSession(<App />, { route: '/search?q=ada' })
      await heading('Buscar')

      await userEvent.click(sidebar().getByRole('link', { name: 'Crear cuenta' }))

      await view.expectUrl('/register?next=%2Fsearch%3Fq%3Dada')
    })

    it('needs a session for the home page, and gives no reason for it', async () => {
      const view = renderSession(<App />, { route: '/' })

      await view.expectUrl('/login?next=%2F')
      expect(await heading('Iniciar sesión')).toBeInTheDocument()
      expect(screen.queryByText(/venció/)).not.toBeInTheDocument()
    })
  })

  describe('an address that does not exist (007, Q21)', () => {
    it.each(['/nowhere', '/u', '/u/ada/nothing'])('says so inside the layout: %s', async (route) => {
      const view = renderSession(<App />, { route })

      await heading('Página no encontrada')
      await view.expectUrl(route)
      expect(document.title).toBe('Página no encontrada · x-challenge')
      expect(sidebar().getByRole('link', { name: 'Buscar' })).toBeInTheDocument()
    })

    it('offers the home page to a user and the search to a visitor', async () => {
      const visitor = renderSession(<App />, { route: '/nowhere' })
      await heading('Página no encontrada')
      expect(within(screen.getByRole('main')).getByRole('link')).toHaveAttribute('href', '/search')
      visitor.unmount()

      asAda('/nowhere')
      await heading('Página no encontrada')
      await waitFor(() => expect(within(screen.getByRole('main')).getByRole('link')).toHaveAttribute('href', '/'))
    })
  })

  it('stays on a public page, as a visitor, when another tab signs out (007, Q18)', async () => {
    const view = asAda('/search')
    await heading('Buscar')

    await view.logoutElsewhere()

    await view.expectUrl('/search')
    expect(sidebar().getByRole('link', { name: 'Iniciar sesión' })).toBeInTheDocument()
    expect(screen.queryByText(/ada/i)).not.toBeInTheDocument()
  })
})
