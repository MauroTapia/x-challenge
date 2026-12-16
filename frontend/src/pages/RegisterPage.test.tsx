import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { createApi } from '../api/client'
import type { AuthLock } from '../api/session/withAuthLock'
import { NETWORK_ERROR } from '../api/formatApiError'
import { tokenStore } from '../api/tokenStore'
import { App } from '../App'
import { createAuthServer, problem } from '../test/authServer'
import { API } from '../test/handlers'
import { renderSession } from '../test/renderSession'

const EVE = { Email: 'eve@example.com', Usuario: 'eve_1', Nombre: 'Eve Polastri', Contraseña: 'correct horse' }

describe('RegisterPage (007, US1)', () => {
  afterEach(() => tokenStore.set(null))

  async function open(options: Parameters<typeof renderSession>[1] = {}) {
    const view = renderSession(<App />, { route: '/register', ...options })
    await screen.findByRole('heading', { name: 'Crear cuenta' })
    return view
  }

  const field = (label: string) => screen.getByLabelText(label)
  async function fillIn(values: Record<string, string> = EVE) {
    for (const [label, value] of Object.entries(values)) {
      await userEvent.clear(field(label))
      await userEvent.type(field(label), value)
    }
  }
  const submit = () => userEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }))

  it('creates the account and lands signed in on the home page', async () => {
    const view = await open()
    await fillIn()

    await submit()

    await view.expectUrl('/')
    expect(view.tab.session.user).toMatchObject({ username: 'eve_1', displayName: 'Eve Polastri' })
    await view.back()
    expect(screen.queryByRole('heading', { name: 'Crear cuenta' })).not.toBeInTheDocument()
  })

  it.each([
    ['/register?next=%2Fu%2Fada', '/u/ada'],
    ['/register?next=%2F%2Fevil.example', '/'],
  ])('lands where next says, if it is safe: %s', async (route, url) => {
    const view = await open({ route })
    await fillIn()

    await submit()

    await view.expectUrl(url)
  })

  it('sends nothing with wrong fields: each says what it accepts, and focus goes to the first', async () => {
    const view = await open()

    await submit()

    for (const label of Object.keys(EVE)) expect(field(label)).toBeInvalid()
    expect(field('Email')).toHaveFocus()
    expect(field('Email')).toHaveAccessibleDescription(/email válido/)
    expect(view.tab.auth.state.calls.register).toBe(0)

    await userEvent.type(field('Email'), 'eve@example.com')
    expect(field('Email')).toBeValid()
  })

  it('rejects a password of 30 characters and 90 bytes before sending it', async () => {
    const view = await open()
    await fillIn({ ...EVE, Contraseña: '€'.repeat(30) })

    await submit()

    expect(field('Contraseña')).toBeInvalid()
    expect(field('Contraseña')).toHaveFocus()
    expect(view.tab.auth.state.calls.register).toBe(0)
  })

  it('says every field that is taken, goes to the first and keeps what was typed', async () => {
    await open()
    await fillIn({ ...EVE, Email: 'ADA@example.com', Usuario: 'Ada' })

    await submit()

    expect(await screen.findByText('Ese email ya está en uso')).toBeInTheDocument()
    expect(field('Email')).toHaveAccessibleDescription(/Ese email ya está en uso/)
    expect(field('Usuario')).toHaveAccessibleDescription(/Ese usuario ya está en uso/)
    expect(field('Email')).toHaveFocus()
    expect(field('Email')).toHaveValue('ADA@example.com')
    expect(field('Contraseña')).toHaveValue(EVE.Contraseña)
  })

  it('sends it once, and says it is busy', async () => {
    const view = await open()
    const release = view.tab.auth.hold('register')
    await fillIn()

    await submit()
    await release.reached
    const button = screen.getByRole('button', { name: 'Creando cuenta…' })
    expect(button).toBeDisabled()
    await userEvent.type(field('Nombre'), '{Enter}')
    await act(async () => release())

    await view.expectUrl('/')
    expect(view.tab.auth.state.calls.register).toBe(1)
  })

  it('says that the account may exist if the server does not answer in time, and offers to sign in', async () => {
    const view = await open({ route: '/register?next=%2Fu%2Fada', api: createApi(API, { timeoutMs: 100 }) })
    view.tab.auth.hold('register')
    await fillIn()

    await submit()

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('No sabemos si se creó tu cuenta. Probá iniciar sesión.')
    expect(field('Usuario')).toHaveValue(EVE.Usuario)
    await userEvent.click(within(alert).getByRole('link', { name: 'Iniciar sesión' }))
    await view.expectUrl('/login?next=%2Fu%2Fada')
  })

  it('is a network error if it gave up before sending it', async () => {
    let free = true
    const lock: AuthLock = (fn, signal) =>
      free ? fn() : new Promise((_resolve, reject) => signal?.addEventListener('abort', () => reject(signal.reason)))
    await open({ api: createApi(API, { timeoutMs: 100, lock }) })
    free = false // another tab takes the lock and never lets go
    await fillIn()

    await submit()

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent(NETWORK_ERROR)
    expect(within(alert).queryByRole('link')).not.toBeInTheDocument()
  })

  it('shows an unexpected failure with its request id, and keeps everything', async () => {
    const view = await open()
    view.tab.auth.failNext('register', problem(500, 'Error inesperado', 'req-500-abc'))
    await fillIn()

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Error inesperado (id: req-500-abc)')
    for (const [label, value] of Object.entries(EVE)) expect(field(label)).toHaveValue(value)
  })

  it('tells password managers what each field is', async () => {
    await open()

    expect(field('Email')).toHaveAttribute('autocomplete', 'email')
    expect(field('Usuario')).toHaveAttribute('autocomplete', 'username')
    expect(field('Contraseña')).toHaveAttribute('autocomplete', 'new-password')
  })

  it('has its title, and a link to sign in that keeps where to go', async () => {
    const view = await open({ route: '/register?next=%2Fu%2Fada' })
    expect(document.title).toBe('Crear cuenta · x-challenge')

    await userEvent.click(screen.getByRole('link', { name: 'Iniciar sesión' }))

    await view.expectUrl('/login?next=%2Fu%2Fada')
  })

  it('can be used although the start-up could not reach the server', async () => {
    const auth = createAuthServer()
    auth.failNext('refresh', 'network')
    const view = await open({ auth })
    await fillIn()

    await submit()

    await view.expectUrl('/')
  })
})
