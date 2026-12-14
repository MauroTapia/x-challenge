import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { App } from './App'
import { renderWithProviders } from './test/render'

describe('App routing', () => {
  it('sends an anonymous visitor of the home page to the login page', () => {
    renderWithProviders(<App isAuthenticated={false} />, { route: '/' })

    expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
  })

  it('shows the home page with navigation to an authenticated user', () => {
    renderWithProviders(<App isAuthenticated />, { route: '/' })

    expect(screen.getByRole('heading', { name: 'Inicio' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Principal' })).toBeInTheDocument()
  })

  it('keeps public routes reachable without a session', () => {
    renderWithProviders(<App isAuthenticated={false} />, { route: '/register' })

    expect(screen.getByRole('heading', { name: 'Crear cuenta' })).toBeInTheDocument()
  })
})
