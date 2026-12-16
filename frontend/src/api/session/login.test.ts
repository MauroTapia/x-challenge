import { delay, http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ADA, ADA_PASSWORD, BOB, createAuthServer, problem, type AuthServer } from '../../test/authServer'
import { fakeLockManager } from '../../test/fakeLockManager'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApi } from '../client'
import { ApiError } from '../errors'
import { tokenStore } from '../tokenStore'
import { AuthTimeoutError } from './authTimeout'
import type { SessionListener, SessionOptions } from './refreshCoordinator'
import { createAuthLock, type AuthLock } from './withAuthLock'

const ADA_LOGIN = { email: 'ada@example.com', password: ADA_PASSWORD }
const EVE = { email: 'eve@example.com', username: 'eve', displayName: 'Eve', password: 'correct horse' }

let auth: AuthServer

beforeEach(() => {
  auth = createAuthServer()
  server.use(...auth.handlers)
})

afterEach(() => tokenStore.set(null))

/** One tab: its session and everything it announced. */
function openTab(options: SessionOptions = {}) {
  const { session } = createApi(API, options)
  const onChange = vi.fn<SessionListener>()
  session.onChange(onChange)
  return { session, changes: onChange.mock.calls }
}

describe('a login while a renewal is in flight (007, Q4)', () => {
  /** A renewal that the server rejects and whose answer, which deletes the cookie, is still on its way. */
  async function rejectedRenewalInFlight(tab: ReturnType<typeof openTab>) {
    const release = auth.hold('refresh')
    const renewal = tab.session.refreshOnce().catch(() => 'rejected')
    await release.reached
    return { release, renewal }
  }

  /**
   * Gives a login that does not wait for the lock the chance to finish first: two whole round trips of other requests,
   * started after it. Releasing the renewal at once would prove nothing, because its 401 would win the race anyway.
   */
  async function letTheLoginOvertake() {
    for (let i = 0; i < 2; i++) await fetch(`${API}/users/me`)
  }

  async function expectAdaSignedIn() {
    expect(auth.jar.cookie).toBe(auth.state.current)
    expect(auth.jar.cookie).not.toBeNull()
    // what the user sees after a reload
    await expect(openTab().session.refreshOnce()).resolves.toMatchObject({ user: ADA })
  }

  it('keeps the user signed in when the renewal of the same tab is rejected late', async () => {
    const tab = openTab()
    const { release, renewal } = await rejectedRenewalInFlight(tab)

    const login = tab.session.login(ADA_LOGIN)
    await letTheLoginOvertake()
    expect(auth.state.calls.login).toBe(0) // still waiting for its turn
    release()
    await Promise.all([login, renewal])

    expect(tab.changes).toEqual([
      [null, null],
      [ADA, null],
    ])
    await expectAdaSignedIn()
  })

  it('keeps the user signed in when the renewal of another tab is rejected late', async () => {
    const lock = createAuthLock(fakeLockManager())
    const { release, renewal } = await rejectedRenewalInFlight(openTab({ lock }))
    const tab = openTab({ lock })

    const login = tab.session.login(ADA_LOGIN)
    await letTheLoginOvertake()
    expect(auth.state.calls.login).toBe(0) // still waiting for its turn
    release()
    await Promise.all([login, renewal])

    expect(tab.changes).toEqual([[ADA, null]])
    await expectAdaSignedIn()
  })

  it('shows what the lock prevents: without it, the late 401 deletes the cookie of the new session', async () => {
    const lock: AuthLock = (fn) => fn()
    const { release, renewal } = await rejectedRenewalInFlight(openTab({ lock }))

    await openTab({ lock }).session.login(ADA_LOGIN)
    release()
    await renewal

    expect(auth.jar.cookie).toBeNull()
  })
})

describe('login and register (007, Q4, Q23)', () => {
  it('opens the session of the user who signs in', async () => {
    const { session, changes } = openTab()

    await session.login({ email: 'bob@example.com', password: 'battery staple' })

    expect(changes).toEqual([[BOB, null]])
    expect(auth.state.validAccess.has(tokenStore.get() ?? '')).toBe(true)
  })

  it('opens the session of the account just created', async () => {
    const { session, changes } = openTab()

    await session.register(EVE)

    expect(changes).toEqual([[expect.objectContaining({ username: 'eve' }), null]])
    expect(auth.state.validAccess.has(tokenStore.get() ?? '')).toBe(true)
  })

  it('opens nothing when the credentials are wrong, and says so', async () => {
    const { session, changes } = openTab()

    const error = await session.login({ ...ADA_LOGIN, password: 'nope' }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 401, problem: { requestId: 'req-401-login' } })
    expect(changes).toEqual([])
    expect(tokenStore.get()).toBeNull()
  })

  it('opens nothing when the account exists, and passes on the fields that clash', async () => {
    const { session, changes } = openTab()

    const error = await session.register({ ...EVE, email: 'ada@example.com', username: 'ADA' }).catch((e: unknown) => e)

    expect(error).toMatchObject({ status: 409, problem: { errors: [{ field: 'email' }, { field: 'username' }] } })
    expect(changes).toEqual([])
  })

  it.each([
    ['login', (tab: ReturnType<typeof openTab>) => tab.session.login(ADA_LOGIN)],
    ['register', (tab: ReturnType<typeof openTab>) => tab.session.register(EVE)],
  ] as const)('%s is sent once: never retried on a 503 or a network error (XIII.1)', async (operation, call) => {
    auth.failNext(operation, 503, 'network')

    await expect(call(openTab())).rejects.toBeInstanceOf(ApiError)
    expect(auth.state.calls[operation]).toBe(1)
    await expect(call(openTab())).rejects.toBeInstanceOf(TypeError)
    expect(auth.state.calls[operation]).toBe(2)
  })

  describe.each([
    ['login', (tab: ReturnType<typeof openTab>) => tab.session.login(ADA_LOGIN)],
    ['register', (tab: ReturnType<typeof openTab>) => tab.session.register(EVE)],
  ] as const)('%s gives up in time', (operation, call) => {
    it('after being sent, if the server never answers', async () => {
      server.use(
        http.post(`${API}/auth/${operation}`, async () => {
          await delay('infinite')
          return HttpResponse.json(problem(500, 'never'))
        }),
      )
      const tab = openTab({ timeoutMs: 20 })

      const error = await call(tab).catch((e: unknown) => e)

      expect(error).toBeInstanceOf(AuthTimeoutError)
      expect(error).toHaveProperty('sent', true)
      expect(tab.changes).toEqual([])
    })

    it('without being sent, if another tab never releases the lock', async () => {
      const neverReleased: AuthLock = (_fn, signal) =>
        new Promise((_resolve, reject) => signal?.addEventListener('abort', () => reject(signal.reason)))

      const error = await call(openTab({ timeoutMs: 20, lock: neverReleased })).catch((e: unknown) => e)

      expect(error).toBeInstanceOf(AuthTimeoutError)
      expect(error).toHaveProperty('sent', false)
      expect(auth.state.calls[operation]).toBe(0)
    })
  })
})
