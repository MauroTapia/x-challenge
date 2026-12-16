import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { GuestOnlyRoute } from '../auth/GuestOnlyRoute'
import { ProtectedRoute } from '../auth/ProtectedRoute'
import { SessionGate } from '../auth/SessionGate'
import { createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'
import { UserMenu } from './UserMenu'

const page = (
  <>
    <UserMenu />
    <p>elsewhere on the page</p>
    <a href="#more">more of the page</a>
  </>
)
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
      <Route path="/" element={<ProtectedRoute>{page}</ProtectedRoute>} />
      <Route path="/search" element={page} />
    </Routes>
  </SessionGate>
)

describe('UserMenu (007, Q8, Q9)', () => {
  afterEach(() => tokenStore.set(null))

  async function signedIn(route = '/search') {
    const auth = createAuthServer()
    auth.signIn()
    const view = renderSession(app, { route, auth })
    return { ...view, button: await screen.findByRole('button', { name: /Ada Lovelace/ }) }
  }
  const logoutButton = () => screen.queryByRole('button', { name: 'Cerrar sesión' })

  it('says who is signed in, and opens', async () => {
    const { button } = await signedIn()
    expect(button).toHaveTextContent('Ada Lovelace@ada')
    expect(button).toHaveAttribute('aria-expanded', 'false')
    expect(logoutButton()).not.toBeInTheDocument()

    await userEvent.click(button)

    expect(button).toHaveAttribute('aria-expanded', 'true')
    expect(logoutButton()).toBeInTheDocument()
  })

  it('closes with Escape and gives the focus back', async () => {
    const { button } = await signedIn()
    await userEvent.click(button)
    await userEvent.tab()
    expect(logoutButton()).toHaveFocus()

    await userEvent.keyboard('{Escape}')

    expect(logoutButton()).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  it('closes when the user goes elsewhere, with the mouse or the keyboard', async () => {
    const { button } = await signedIn()
    await userEvent.click(button)
    await userEvent.click(screen.getByText('elsewhere on the page'))
    expect(logoutButton()).not.toBeInTheDocument()

    await userEvent.click(button)
    await userEvent.tab() // the logout button
    await userEvent.tab() // out
    expect(screen.getByRole('link', { name: 'more of the page' })).toHaveFocus()
    expect(logoutButton()).not.toBeInTheDocument()
  })

  it.each(['/', '/search'])(
    'signs out without asking, from %s to /login, with nowhere to come back to',
    async (route) => {
      const view = await signedIn(route)
      await userEvent.click(view.button)

      await userEvent.click(logoutButton()!)

      await view.expectUrl('/login')
      expect(screen.getByText('login form')).toBeInTheDocument()
      expect(view.tab.session).toMatchObject({ user: null, endedBy: 'logout' })
      expect(view.tab.auth.state.calls.logout).toBe(1)
    },
  )

  it('shows nothing to a visitor', async () => {
    renderSession(app, { route: '/search' })
    await screen.findByText('elsewhere on the page')

    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })
})
