import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'
import { Layout } from './Layout'

// jsdom applies no styles: here both navigations exist at once. Which one shows at each width is e2e/layout.spec.ts.
describe('Layout (007, Q9, Q20)', () => {
  afterEach(() => tokenStore.set(null))

  async function signedIn(route: string) {
    const auth = createAuthServer()
    auth.signIn()
    const view = renderSession(<Layout>page</Layout>, { route, auth })
    await screen.findAllByRole('button', { name: /Ada Lovelace/ })
    return view
  }

  describe.each(['Principal', 'Inferior'])('navigation "%s"', (name) => {
    const nav = () => within(screen.getByRole('navigation', { name }))

    it('has the sections of a signed-in user', async () => {
      await signedIn('/')

      expect(
        nav()
          .getAllByRole('link')
          .map((link) => [link.textContent, link.getAttribute('href')]),
      ).toEqual([
        ['Inicio', '/'],
        ['Buscar', '/search'],
        ['Perfil', '/u/ada'],
      ])
    })

    it.each([
      ['/', 'Inicio'],
      ['/search?q=bob', 'Buscar'],
      ['/u/ada', 'Perfil'],
    ])('marks only the current one: %s', async (route, current) => {
      await signedIn(route)

      expect(nav().getByRole('link', { current: 'page' })).toHaveTextContent(current)
    })

    it('marks none on the profile of someone else', async () => {
      await signedIn('/u/bob')

      expect(nav().queryByRole('link', { current: 'page' })).not.toBeInTheDocument()
    })
  })

  it('has the user menu at the top on phones and in the sidebar elsewhere, and one main area', async () => {
    await signedIn('/')

    expect(within(screen.getByRole('banner')).getByRole('button', { name: /Ada Lovelace/ })).toBeInTheDocument()
    expect(within(screen.getByRole('complementary')).getByRole('button', { name: /Ada Lovelace/ })).toBeInTheDocument()
    expect(screen.getByRole('main')).toHaveTextContent('page')
  })

  it('lets keyboard users skip to the page', async () => {
    await signedIn('/')

    await userEvent.tab()

    expect(screen.getByRole('link', { name: 'Ir al contenido' })).toHaveFocus()
    expect(screen.getByRole('link', { name: 'Ir al contenido' })).toHaveAttribute('href', '#contenido')
    expect(screen.getByRole('main')).toHaveAttribute('id', 'contenido')
  })
})
