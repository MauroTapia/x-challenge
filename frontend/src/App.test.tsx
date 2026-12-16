import { screen, within } from '@testing-library/react'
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
})
