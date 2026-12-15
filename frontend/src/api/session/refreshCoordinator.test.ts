import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createAuthServer, problem, type AuthServer } from '../../test/authServer'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApi } from '../client'
import { tokenStore } from '../tokenStore'
import { SessionExpiredError } from './refreshCoordinator'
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

  function signedInWithExpiredAccessToken() {
    tokenStore.set(auth.signIn())
    auth.expireAccessTokens()
  }

  it('shares one refresh among three concurrent 401s and replays each request once', async () => {
    signedInWithExpiredAccessToken()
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
    tokenStore.set('stale-access')
    auth.signIn()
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
    tokenStore.set(auth.signIn())
    server.use(http.get(`${API}/users/me`, () => HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })))

    const { response } = await api.client.GET('/users/me')

    expect(response.status).toBe(401)
    expect(auth.state.refreshCalls).toBe(1)
    expect(tokenStore.get()).toBeNull()
    expect(changes).toEqual(['ada', null])
  })

  it('clears the session and reports it expired when the refresh is rejected', async () => {
    signedInWithExpiredAccessToken()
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
      signedInWithExpiredAccessToken()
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
