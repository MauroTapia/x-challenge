import { delay, http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ADA, BOB, createAuthServer, problem, type AuthServer } from '../../test/authServer'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApi } from '../client'
import { tokenStore } from '../tokenStore'
import { AuthTimeoutError } from './authTimeout'
import { SessionExpiredError, type SessionListener } from './refreshCoordinator'
import type { AuthLock } from './withAuthLock'

describe('refresh coordinator and 401 interceptor (XIII.4, Q16, Q17)', () => {
  let auth: AuthServer
  let api: ReturnType<typeof createApi>
  let changes: (string | null)[]

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
    api = createApi(API)
    changes = []
    api.session.onChange((user) => changes.push(user?.username ?? null))
  })

  afterEach(() => tokenStore.set(null))

  /** A session open on this tab, as the app has it: token and user. What happens from here on is what counts. */
  async function signedIn() {
    auth.signIn()
    await api.session.refreshOnce()
    auth.state.refreshCalls = 0
    changes.length = 0
  }

  async function signedInWithExpiredAccessToken() {
    await signedIn()
    auth.expireAccessTokens()
  }

  it('shares one refresh among three concurrent 401s and replays each request once', async () => {
    await signedInWithExpiredAccessToken()
    const meCalls: string[] = []
    server.events.on('request:start', ({ request }) => {
      if (request.url.endsWith('/users/me')) meCalls.push(request.headers.get('Authorization') ?? '')
    })

    const results = await Promise.all([
      api.client.GET('/users/me'),
      api.client.GET('/users/me'),
      api.client.GET('/users/me'),
    ])

    expect(auth.state.refreshCalls).toBe(1)
    expect(results.map((r) => r.response.status)).toEqual([200, 200, 200])
    expect(meCalls).toHaveLength(6) // 3 originals + 3 replays, each once
    expect(meCalls.slice(3)).toEqual(Array(3).fill(`Bearer ${tokenStore.get()}`))
    expect(changes).toEqual(['ada'])
    server.events.removeAllListeners()
  })

  it('replays a request with its body', async () => {
    await signedIn()
    const bodies: unknown[] = []
    let first = true
    server.use(
      http.post(`${API}/tweets`, async ({ request }) => {
        bodies.push(await request.json())
        if (first) {
          first = false
          return HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })
        }
        return HttpResponse.json({}, { status: 201 })
      }),
    )

    const { response } = await api.client.POST('/tweets', { body: { content: 'hola' } })

    expect(response.status).toBe(201)
    expect(bodies).toEqual([{ content: 'hola' }, { content: 'hola' }])
  })

  it('does not refresh again when the replay is rejected too, and clears the session', async () => {
    await signedIn()
    server.use(http.get(`${API}/users/me`, () => HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })))

    const { response } = await api.client.GET('/users/me')

    expect(response.status).toBe(401)
    expect(auth.state.refreshCalls).toBe(1)
    expect(tokenStore.get()).toBeNull()
    expect(changes).toEqual(['ada', null])
  })

  it('clears the session and reports it expired when the refresh is rejected', async () => {
    await signedInWithExpiredAccessToken()
    auth.state.refreshFailure = 401

    const { response, error } = await api.client.GET('/users/me')

    expect(response.status).toBe(401)
    expect(error?.requestId).toBe('req-401-me')
    expect(auth.state.refreshCalls).toBe(1)
    expect(tokenStore.get()).toBeNull()
    expect(changes).toEqual([null])
  })

  it.each(['network', 503] as const)(
    'keeps the session and surfaces the original error when the refresh fails with %s',
    async (failure) => {
      await signedInWithExpiredAccessToken()
      const accessBefore = tokenStore.get()
      auth.state.refreshFailure = failure

      const { response, error } = await api.client.GET('/users/me')

      expect(response.status).toBe(401)
      expect(error?.requestId).toBe('req-401-me')
      expect(tokenStore.get()).toBe(accessBefore)
      expect(changes).toEqual([])
    },
  )

  it('does not intercept a 401 of a request sent without a bearer', async () => {
    const { response } = await api.client.GET('/users/me')

    expect(response.status).toBe(401)
    expect(auth.state.refreshCalls).toBe(0)
  })

  it('does not intercept a 401 from /auth/*', async () => {
    tokenStore.set(auth.signIn())
    server.use(http.post(`${API}/auth/login`, () => HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })))

    const { response } = await api.client.POST('/auth/login', { body: { email: 'a@b.c', password: 'wrong' } })

    expect(response.status).toBe(401)
    expect(auth.state.refreshCalls).toBe(0)
  })

  it('makes one refresh call for concurrent refreshOnce calls and announces the user', async () => {
    auth.signIn()

    const [a, b] = await Promise.all([api.session.refreshOnce(), api.session.refreshOnce()])

    expect(auth.state.refreshCalls).toBe(1)
    expect(a).toBe(b)
    expect(tokenStore.get()).toBe(a.accessToken)
    expect(changes).toEqual(['ada'])
  })

  it('rejects refreshOnce with SessionExpiredError on 401 and lets a later call try again', async () => {
    await expect(api.session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    auth.signIn()
    await expect(api.session.refreshOnce()).resolves.toMatchObject({ user: { username: 'ada' } })
    expect(auth.state.refreshCalls).toBe(2)
  })

  it('runs the refresh inside the auth lock', async () => {
    let acquired = 0
    const lock: AuthLock = (fn) => {
      acquired += 1
      return fn()
    }
    const locked = createApi(API, { lock })
    auth.signIn()

    await locked.session.refreshOnce()

    expect(acquired).toBe(1)
  })
})

describe('time limit of a renewal (007, Q23)', () => {
  let auth: AuthServer
  let changes: (string | null)[]

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
    changes = []
  })

  afterEach(() => {
    tokenStore.set(null)
    vi.restoreAllMocks()
  })

  function apiWithLimit(timeoutMs: number, lock?: AuthLock) {
    const api = createApi(API, { timeoutMs, lock })
    api.session.onChange((user) => changes.push(user?.username ?? null))
    return api
  }

  /** The server accepts the next renewal and never answers it. */
  function nextRenewalHangs() {
    server.use(
      http.post(
        `${API}/auth/refresh`,
        async () => {
          await delay('infinite')
          return HttpResponse.json({})
        },
        { once: true },
      ),
    )
  }

  it('gives up on a server that never answers, as a network error, and a retry asks again', async () => {
    auth.signIn()
    nextRenewalHangs()
    const api = apiWithLimit(20)

    const error = await api.session.refreshOnce().catch((e: unknown) => e)

    expect(error).toBeInstanceOf(AuthTimeoutError)
    expect(error).toBeInstanceOf(TypeError) // the shape formatApiError and shouldRetry know as a network error
    expect(error).toHaveProperty('sent', true)
    expect(changes).toEqual([])
    await expect(apiWithLimit(1000).session.refreshOnce()).resolves.toMatchObject({ user: { username: 'ada' } })
  })

  it('the same coordinator can ask again after giving up', async () => {
    auth.signIn()
    nextRenewalHangs()
    const api = apiWithLimit(50)
    await expect(api.session.refreshOnce()).rejects.toBeInstanceOf(AuthTimeoutError)

    await expect(api.session.refreshOnce()).resolves.toMatchObject({ user: { username: 'ada' } })
  })

  it('counts the wait for the lock, and says the request was never sent', async () => {
    auth.signIn()
    const neverReleased: AuthLock = (_fn, signal) =>
      new Promise((_resolve, reject) => signal?.addEventListener('abort', () => reject(signal.reason)))

    const error = await apiWithLimit(20, neverReleased)
      .session.refreshOnce()
      .catch((e: unknown) => e)

    expect(error).toBeInstanceOf(AuthTimeoutError)
    expect(error).toHaveProperty('sent', false)
    expect(auth.state.calls.refresh).toBe(0)
  })

  it('recognises the AbortError that WebKit rejects with, instead of TimeoutError', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      (request) =>
        new Promise((_resolve, reject) =>
          (request as Request).signal.addEventListener('abort', () =>
            reject(new DOMException('Fetch is aborted', 'AbortError')),
          ),
        ),
    )

    await expect(apiWithLimit(20).session.refreshOnce()).rejects.toBeInstanceOf(AuthTimeoutError)
  })

  it('leaves an answer alone even if the limit passes while it is handled', async () => {
    const answeredLate: AuthLock = async (fn, signal) => {
      const result = await fn().catch((e: unknown) => e)
      await new Promise((resolve) => signal?.addEventListener('abort', resolve))
      throw result
    }

    // no cookie: a 401
    await expect(apiWithLimit(100, answeredLate).session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)
  })

  it('during use, keeps the session and returns the original 401', async () => {
    tokenStore.set(auth.signIn())
    auth.expireAccessTokens()
    const tokenBefore = tokenStore.get()
    nextRenewalHangs()

    const { response, error } = await apiWithLimit(20).client.GET('/users/me')

    expect(response.status).toBe(401)
    expect(error?.requestId).toBe('req-401-me')
    expect(tokenStore.get()).toBe(tokenBefore)
    expect(changes).toEqual([])
  })

  it('is 8 seconds unless told otherwise', async () => {
    auth.signIn()
    const timeout = vi.spyOn(AbortSignal, 'timeout')

    await createApi(API).session.refreshOnce()

    expect(timeout).toHaveBeenCalledExactlyOnceWith(8000)
  })
})

describe('why the session changed (007, Q17, Q18, Q24)', () => {
  let auth: AuthServer
  let api: ReturnType<typeof createApi>
  let onChange: ReturnType<typeof vi.fn<SessionListener>>

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
    api = createApi(API)
    onChange = vi.fn<SessionListener>()
    api.session.onChange(onChange)
  })

  afterEach(() => tokenStore.set(null))

  it('gives the user and no reason when the session is renewed', async () => {
    auth.signIn(BOB)

    await api.session.refreshOnce()

    expect(onChange.mock.calls).toEqual([[BOB, null]])
  })

  it('gives no reason when the start-up renewal finds no session: nothing ended', async () => {
    await expect(api.session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    expect(onChange.mock.calls).toEqual([[null, null]])
  })

  it('says it expired when a session that was open on this tab is rejected', async () => {
    auth.signIn()
    await api.session.refreshOnce()
    auth.state.refreshFailure = 401

    await expect(api.session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    expect(onChange.mock.calls).toEqual([
      [ADA, null],
      [null, 'expired'],
    ])
  })

  it('says it expired when the request is rejected again after renewing', async () => {
    auth.signIn()
    await api.session.refreshOnce()
    onChange.mockClear()
    server.use(http.get(`${API}/users/me`, () => HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })))

    await api.client.GET('/users/me')

    expect(onChange.mock.calls).toEqual([
      [ADA, null],
      [null, 'expired'],
    ])
  })

  it.each(['logout', 'logout-elsewhere', 'expired'] as const)('drops the token and passes on "%s"', async (reason) => {
    auth.signIn()
    await api.session.refreshOnce()
    onChange.mockClear()

    api.session.end(reason)

    expect(tokenStore.get()).toBeNull()
    expect(onChange.mock.calls).toEqual([[null, reason]])
  })

  it('stays silent when there is no session to end, so the first reason stands', async () => {
    auth.signIn()
    await api.session.refreshOnce()
    onChange.mockClear()

    api.session.end('logout')
    api.session.end('logout-elsewhere') // the tab hears its own broadcast

    expect(onChange.mock.calls).toEqual([[null, 'logout']])
  })

  it('does not end the session when the renewal fails without an answer about it', async () => {
    auth.signIn()
    auth.failNext('refresh', 'network', 503)

    await expect(api.session.refreshOnce()).rejects.toBeInstanceOf(TypeError)
    await expect(api.session.refreshOnce()).rejects.toThrow()

    expect(onChange).not.toHaveBeenCalled()
  })
})
