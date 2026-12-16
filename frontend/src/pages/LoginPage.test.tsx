import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { App } from '../App'
import { createAuthServer, problem } from '../test/authServer'
import { renderSession } from '../test/renderSession'

describe('LoginPage (007, US2)', () => {
  afterEach(() => tokenStore.set(null))

  async function open(options: Parameters<typeof renderSession>[1] = {}) {
    const view = renderSession(<App />, { route: '/login', ...options })
    await screen.findByRole('heading', { name: 'Iniciar sesión' })
    return view
  }

  const email = () => screen.getByLabelText('Email')
  const password = () => screen.getByLabelText('Contraseña')
  const submit = () => userEvent.click(screen.getByRole('button', { name: 'Iniciar sesión' }))
  async function fillIn(emailText = 'ada@example.com', passwordText = 'correct horse') {
    await userEvent.type(email(), emailText)
    await userEvent.type(password(), passwordText)
  }

  it('signs in and goes home, and "back" does not return to the form', async () => {
    const view = renderSession(<App />, { route: '/register' })
    await screen.findByRole('heading', { name: 'Crear cuenta' })
    await view.goTo('/login')
    await fillIn(' ADA@example.com ')

    await submit()

    await view.expectUrl('/')
    expect(view.tab.session.user?.username).toBe('ada')
    await view.back()
    expect(screen.queryByRole('heading', { name: 'Iniciar sesión' })).not.toBeInTheDocument()
  })

  it.each([
    ['/login?next=%2Fu%2Fbob%3Ftab%3Dlikes', '/u/bob?tab=likes'],
    ['/login?next=%2F%2Fevil.example', '/'],
    ['/login?next=https%3A%2F%2Fevil.example', '/'],
  ])('goes back to where the visitor was going, if it is safe: %s', async (route, url) => {
    const view = await open({ route })
    await fillIn()

    await submit()

    await view.expectUrl(url)
  })

  it('does not say which one is wrong; keeps the email, empties the password and goes to it', async () => {
    const view = await open()
    await fillIn('ada@example.com', 'nope')

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent(/^Email o contraseña incorrectos$/)
    expect(email()).toHaveValue('ada@example.com')
    expect(password()).toHaveValue('')
    expect(password()).toHaveFocus()

    await userEvent.type(password(), 'correct horse{Enter}')
    await view.expectUrl('/')
  })

  it('asks for what is missing without sending anything or mentioning the rules of a password', async () => {
    const view = await open()

    await submit()

    expect(email()).toHaveAccessibleDescription('Escribí tu email')
    expect(password()).toHaveAccessibleDescription('Escribí tu contraseña')
    expect(email()).toHaveFocus()
    expect(view.tab.auth.state.calls.login).toBe(0)
  })

  it('says it is busy while it signs in', async () => {
    const view = await open()
    const release = view.tab.auth.hold('login')
    await fillIn()

    await submit()

    expect(screen.getByRole('button', { name: 'Iniciando sesión…' })).toBeDisabled()
    await act(async () => release())
    await view.expectUrl('/')
  })

  it('shows an unexpected failure with its request id, and keeps what was typed', async () => {
    const view = await open()
    view.tab.auth.failNext('login', problem(500, 'Error inesperado', 'req-500-abc'))
    await fillIn()

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Error inesperado (id: req-500-abc)')
    expect(password()).toHaveValue('correct horse')
  })

  it('sends someone already signed in on to where they were going', async () => {
    const auth = createAuthServer()
    auth.signIn()

    const view = renderSession(<App />, { route: '/login?next=%2Fu%2Fbob', auth })

    await view.expectUrl('/u/bob')
  })

  it('can be used although the start-up could not reach the server', async () => {
    const auth = createAuthServer()
    auth.failNext('refresh', 'network')
    const view = await open({ auth })
    await fillIn()

    await submit()

    await view.expectUrl('/')
  })

  it('tells password managers what each field is', async () => {
    await open()

    expect(email()).toHaveAttribute('autocomplete', 'email')
    expect(password()).toHaveAttribute('autocomplete', 'current-password')
  })

  it('has its title, and a link to register that keeps where to go', async () => {
    const view = await open({ route: '/login?next=%2Fu%2Fbob' })
    expect(document.title).toBe('Iniciar sesión · x-challenge')

    await userEvent.click(screen.getByRole('link', { name: 'Crear cuenta' }))

    await view.expectUrl('/register?next=%2Fu%2Fbob')
  })
})
