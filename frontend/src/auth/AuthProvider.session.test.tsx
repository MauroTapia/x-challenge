import { act, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createApi, type Api } from '../api/client'
import { tokenStore } from '../api/tokenStore'
import { ADA_PASSWORD, BOB_PASSWORD, createAuthServer, type AuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import type { AuthContextValue } from './authContext'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './useAuth'

const ADA_LOGIN = { email: 'ada@example.com', password: ADA_PASSWORD }
const BOB_LOGIN = { email: 'bob@example.com', password: BOB_PASSWORD }

describe('AuthProvider: how the session ended (007, Q16 to Q18)', () => {
  let auth: AuthServer
  let api: Api
  let value: AuthContextValue
  let channel: BroadcastChannel
  let otherTab: BroadcastChannel
  let heard: number

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
    api = createApi(API, { wait: async () => undefined })
    heard = 0
    channel = new BroadcastChannel('auth')
    channel.onmessage = () => (heard += 1)
    otherTab = new BroadcastChannel('auth')
  })

  afterEach(() => {
    channel.close()
    otherTab.close()
    tokenStore.set(null)
  })

  function Probe() {
    const current = useAuth()
    value = current // a window into the context, for the test to call it
    const { status, user, endedBy, logoutFailed } = current
    return <p data-testid="auth">{[status, user?.username ?? '-', endedBy ?? '-', logoutFailed].join(' ')}</p>
  }

  function renderAuth() {
    renderWithProviders(
      <AuthProvider api={api}>
        <Probe />
      </AuthProvider>,
    )
  }

  const expectAuth = (text: string) => waitFor(() => expect(screen.getByTestId('auth')).toHaveTextContent(text))

  async function signedIn() {
    auth.signIn()
    renderAuth()
    await expectAuth('authenticated ada - false')
  }

  /** The messages sent so far have reached every tab, this one included. */
  async function broadcastsDelivered(count: number) {
    await waitFor(() => expect(heard).toBe(count))
    await act(async () => undefined)
  }

  it('gives no reason to a visitor who never had a session', async () => {
    renderAuth()

    await expectAuth('anonymous - - false')
  })

  it('says "logout" after signing out here, also once the tab has heard its own broadcast', async () => {
    await signedIn()

    await act(() => value.logout())
    await broadcastsDelivered(2)

    await expectAuth('anonymous - logout false')
  })

  it('says "logout-elsewhere" when another tab signs out', async () => {
    await signedIn()

    await act(async () => otherTab.postMessage({ type: 'logout' }))

    await expectAuth('anonymous - logout-elsewhere false')
    expect(api.session.userId()).toBeNull()
  })

  it('says "expired" when the server no longer accepts the session', async () => {
    await signedIn()
    auth.expireAccessTokens()
    auth.state.refreshFailure = 401

    await act(async () => void (await api.client.GET('/users/me')))

    await expectAuth('anonymous - expired false')
  })

  it('discards its own renewal in flight when another tab signs out', async () => {
    await signedIn()
    const release = auth.hold('refresh')
    const renewal = api.session.refreshOnce().catch(() => 'discarded')
    await release.reached

    await act(async () => otherTab.postMessage({ type: 'logout' }))
    await expectAuth('anonymous - logout-elsewhere false')
    await act(async () => {
      release()
      await renewal
    })

    await expectAuth('anonymous - logout-elsewhere false')
  })

  it('becomes anonymous when another tab signs out during the start-up', async () => {
    auth.signIn()
    const release = auth.hold('refresh')
    renderAuth()
    await release.reached
    const startUp = api.session.refreshOnce().catch(() => 'discarded') // joins the one in flight

    await act(async () => otherTab.postMessage({ type: 'logout' }))
    await broadcastsDelivered(1)
    await act(async () => {
      release() // a valid session, but already over
      await startUp
    })

    await expectAuth('anonymous - - false')
    expect(await startUp).toBe('discarded')
  })

  it('signs in and registers, and forgets how the last session ended', async () => {
    await signedIn()
    await act(() => value.logout())
    await expectAuth('anonymous - logout false')

    await act(() => value.login(BOB_LOGIN))
    await expectAuth('authenticated bob - false')
    await act(() => value.logout())
    await act(() =>
      value.register({ email: 'eve@example.com', username: 'eve', displayName: 'Eve', password: 'correct horse' }),
    )
    await expectAuth('authenticated eve - false')
  })

  it('passes on the error of a rejected login and changes nothing', async () => {
    renderAuth()
    await expectAuth('anonymous - - false')

    await expect(value.login({ ...ADA_LOGIN, password: 'nope' })).rejects.toMatchObject({ status: 401 })

    await expectAuth('anonymous - - false')
  })

  it('stays signed in when the login follows a logout at once, whatever its broadcasts do', async () => {
    await signedIn()

    await act(async () => {
      void value.logout()
      await value.login(BOB_LOGIN)
    })
    await broadcastsDelivered(2)

    await expectAuth('authenticated bob - false')
  })

  it('opens the session from the form even if the start-up could not reach the server', async () => {
    auth.failNext('refresh', 'network')
    renderAuth()
    await expectAuth('error - - false')

    await act(() => value.login(ADA_LOGIN))

    await expectAuth('authenticated ada - false')
  })

  describe('when the server cannot be told about the logout', () => {
    async function failedLogout() {
      await signedIn()
      auth.failNext('logout', 503, 503, 503)
      await act(() => value.logout()) // does not reject
      await expectAuth('anonymous - logout true')
    }

    it('signs out anyway, says so, and forgets it once a retry works', async () => {
      await failedLogout()

      await act(() => value.logout())

      await expectAuth('anonymous - logout false')
      expect(auth.state.current).toBeNull()
    })

    it('keeps saying so if the retry fails too', async () => {
      await failedLogout()
      auth.failNext('logout', 500)

      await act(() => value.logout())

      await expectAuth('anonymous - logout true')
    })

    it('forgets it when someone signs in', async () => {
      await failedLogout()

      await act(() => value.login(BOB_LOGIN))

      await expectAuth('authenticated bob - false')
    })
  })
})
