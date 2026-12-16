import { http, HttpResponse, type HttpHandler } from 'msw'
import type { AuthResponse, LoginRequest, Problem, RegisterRequest } from '../api/types'
import { API } from './handlers'

/** A Problem body as the backend sends it. */
export const problem = (status: number, title: string, requestId = `req-${status}-0001`): Problem => ({
  type: 'about:blank',
  title,
  status,
  requestId,
})

type User = AuthResponse['user']

export const ADA: User = {
  id: '00000000-0000-0000-0000-00000000ada1',
  username: 'ada',
  displayName: 'Ada Lovelace',
}
export const ADA_PASSWORD = 'correct horse'

export const BOB: User = {
  id: '00000000-0000-0000-0000-00000000b0b1',
  username: 'bob',
  displayName: 'Bob Kahn',
}
export const BOB_PASSWORD = 'battery staple'

type Operation = 'refresh' | 'login' | 'register' | 'logout'
/** A queued answer: the network fails, a status with a plain Problem, or a whole Problem. */
type Failure = 'network' | number | Problem

/**
 * In-memory stand-in for the auth backend (001-auth R12 and T059, 007 T001). It keeps the server-side rotation state
 * like RefreshTokenService: a refresh token works once; presenting it again is recorded as reuse. Node's fetch has no
 * cookie jar, so `jar` plays the browser's cookie, shared by every "tab" of a test. As in a browser, the cookie
 * changes when the answer arrives, not when the server decides it: see `hold`.
 */
export function createAuthServer() {
  let counter = 0
  const accounts = new Map([
    ['ada@example.com', { user: ADA, password: ADA_PASSWORD }],
    ['bob@example.com', { user: BOB, password: BOB_PASSWORD }],
  ])
  const state = {
    current: null as string | null,
    currentUser: ADA,
    revoked: new Set<string>(),
    validAccess: new Set<string>(),
    calls: { refresh: 0, login: 0, register: 0, logout: 0 } as Record<Operation, number>,
    refreshCalls: 0,
    inFlight: 0,
    maxInFlight: 0,
    reuse: [] as string[],
    /** What /auth/refresh answers instead of rotating, when set. */
    refreshFailure: null as null | 'network' | 401 | 503,
  }
  const jar = { cookie: null as string | null }
  const queued: Record<Operation, Failure[]> = { refresh: [], login: [], register: [], logout: [] }
  const gates: Partial<Record<Operation, { reached: () => void; opened: Promise<void> }>> = {}

  /** Opens a session on the server. The browser gets the cookie when the answer arrives. */
  function issue(user: User) {
    counter += 1
    state.current = `refresh-${counter}`
    state.currentUser = user
    const access = `access-${counter}`
    state.validAccess.add(access)
    const body: AuthResponse = { accessToken: access, tokenType: 'Bearer', expiresIn: 900, user }
    return { cookie: state.current, access, body }
  }

  /** A signed-in session: valid cookie and a valid access token. */
  function signIn(user: User = ADA): string {
    const { cookie, access } = issue(user)
    jar.cookie = cookie
    return access
  }

  /** Every access token issued so far stops working (15 minutes went by). */
  function expireAccessTokens() {
    state.validAccess.clear()
  }

  /** The next calls to `operation` get these answers, in order, before the normal behaviour resumes. */
  function failNext(operation: Operation, ...failures: Failure[]) {
    queued[operation].push(...failures)
  }

  /**
   * Holds the next answer to `operation` after the server has decided it and before the browser gets it. Call the
   * result to let it go; its `reached` resolves once the request is being held.
   */
  function hold(operation: Operation) {
    let open!: () => void
    let reach!: () => void
    const reached = new Promise<void>((resolve) => (reach = resolve))
    gates[operation] = { reached: reach, opened: new Promise<void>((resolve) => (open = resolve)) }
    return Object.assign(() => open(), { reached })
  }

  async function passGate(operation: Operation) {
    const gate = gates[operation]
    if (!gate) return
    delete gates[operation]
    gate.reached()
    await gate.opened
  }

  /** The queued failure for this call, if any, once its gate opens. */
  async function queuedFailure(operation: Operation) {
    const failure = queued[operation].shift()
    if (failure === undefined) return null
    await passGate(operation)
    if (failure === 'network') return HttpResponse.error()
    const body = typeof failure === 'number' ? problem(failure, `Status ${failure}`) : failure
    return HttpResponse.json(body, { status: body.status })
  }

  const isAuthorized = (request: Request) => {
    const header = request.headers.get('Authorization') ?? ''
    return state.validAccess.has(header.replace(/^Bearer /, ''))
  }

  /** The answer to a renewal, decided from the cookie it carried, and the cookie it leaves. */
  function decideRefresh(presented: string | null) {
    const rejected = { cookie: null, body: null }
    if (state.refreshFailure === 401 || presented === null) return rejected
    if (state.revoked.has(presented)) {
      state.reuse.push(presented)
      return rejected
    }
    if (presented !== state.current) return rejected
    state.revoked.add(presented)
    return issue(state.currentUser)
  }

  const handlers: HttpHandler[] = [
    http.post(`${API}/auth/refresh`, async () => {
      state.calls.refresh += 1
      state.refreshCalls += 1
      state.inFlight += 1
      state.maxInFlight = Math.max(state.maxInFlight, state.inFlight)
      try {
        const presented = jar.cookie
        // let any other refresh that is in flight reach this point too: overlap shows up as maxInFlight > 1
        for (let i = 0; i < 5; i++) await Promise.resolve()
        const failure = await queuedFailure('refresh')
        if (failure) return failure
        if (state.refreshFailure === 'network') return HttpResponse.error()
        if (state.refreshFailure === 503) {
          return HttpResponse.json(problem(503, 'Service Unavailable', 'req-503-refresh'), { status: 503 })
        }
        const { cookie, body } = decideRefresh(presented)
        await passGate('refresh')
        jar.cookie = cookie // every 401 deletes it too (001-auth, Q24)
        return body ? HttpResponse.json(body) : HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })
      } finally {
        state.inFlight -= 1
      }
    }),
    http.post<never, LoginRequest>(`${API}/auth/login`, async ({ request }) => {
      state.calls.login += 1
      const failure = await queuedFailure('login')
      if (failure) return failure
      const { email, password } = await request.json()
      const account = accounts.get(email.trim().toLowerCase())
      const session = account?.password === password ? issue(account.user) : null
      await passGate('login')
      if (!session) return HttpResponse.json(problem(401, 'Unauthorized', 'req-401-login'), { status: 401 })
      jar.cookie = session.cookie
      return HttpResponse.json(session.body)
    }),
    http.post<never, RegisterRequest>(`${API}/auth/register`, async ({ request }) => {
      state.calls.register += 1
      const failure = await queuedFailure('register')
      if (failure) return failure
      const { email, username, displayName, password } = await request.json()
      const key = email.trim().toLowerCase()
      const taken = [...accounts.values()].some((a) => a.user.username.toLowerCase() === username.toLowerCase())
      const errors = [...(accounts.has(key) ? ['email'] : []), ...(taken ? ['username'] : [])]
      if (errors.length > 0) {
        await passGate('register')
        const body = {
          ...problem(409, 'Conflict', 'req-409-register'),
          errors: errors.map((field) => ({ field, message: 'already taken' })),
        }
        return HttpResponse.json(body, { status: 409 })
      }
      const id = `00000000-0000-0000-0000-${String(accounts.size).padStart(12, '0')}`
      const user = { id, username, displayName: displayName.trim() }
      accounts.set(key, { user, password })
      const session = issue(user)
      await passGate('register')
      jar.cookie = session.cookie
      return HttpResponse.json(session.body, { status: 201 })
    }),
    http.post(`${API}/auth/logout`, async () => {
      state.calls.logout += 1
      const failure = await queuedFailure('logout')
      if (failure) return failure
      if (jar.cookie !== null && jar.cookie === state.current) state.current = null
      await passGate('logout')
      jar.cookie = null
      return new HttpResponse(null, { status: 204 })
    }),
    http.get(`${API}/users/me`, ({ request }) =>
      isAuthorized(request)
        ? HttpResponse.json({
            ...state.currentUser,
            bio: '',
            createdAt: '2026-12-14T17:00:00Z',
            followersCount: 0,
            followingCount: 0,
            tweetsCount: 0,
            followedByMe: false,
          })
        : HttpResponse.json(problem(401, 'Unauthorized', 'req-401-me'), { status: 401 }),
    ),
  ]

  return { state, jar, handlers, signIn, expireAccessTokens, failNext, hold }
}

export type AuthServer = ReturnType<typeof createAuthServer>
