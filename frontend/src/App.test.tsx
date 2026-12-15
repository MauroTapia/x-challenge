import { screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { App } from './App'
import { createApi } from './api/client'
import { tokenStore } from './api/tokenStore'
import { AuthProvider } from './auth/AuthProvider'
import { createAuthServer } from './test/authServer'
import { API } from './test/handlers'
import { renderWithProviders } from './test/render'
import { server } from './test/server'

function renderApp(route: string) {
  return renderWithProviders(
    <AuthProvider api={createApi(API)}>
      <App />
    </AuthProvider>,
    { route },
  )
}

describe('App routing', () => {
  afterEach(() => tokenStore.set(null))

  it('sends an anonymous visitor of the home page to the login page', async () => {
    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
  })

  it('shows the home page with navigation to an authenticated user', async () => {
    const auth = createAuthServer()
    server.use(...auth.handlers)
    auth.signIn()

    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Inicio' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Principal' })).toBeInTheDocument()
  })

  it('keeps public routes reachable without a session', async () => {
    renderApp('/register')

    expect(await screen.findByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
  })
})
