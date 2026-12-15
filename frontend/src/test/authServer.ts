import { http, HttpResponse, type HttpHandler } from 'msw'
import type { AuthResponse, Problem } from '../api/types'
import { API } from './handlers'

/** A Problem body as the backend sends it. */
export const problem = (status: number, title: string, requestId = `req-${status}-0001`): Problem => ({
  type: 'about:blank',
  title,
  status,
  requestId,
})

export const ADA: AuthResponse['user'] = {
  id: '00000000-0000-0000-0000-00000000ada1',
  username: 'ada',
  displayName: 'Ada Lovelace',
}

/**
 * In-memory stand-in for the auth backend (research R12, T059). It keeps the server-side rotation state like
 * RefreshTokenService: a refresh token works once; presenting it again is recorded as reuse. Node's fetch has
 * no cookie jar, so `jar` plays the browser's cookie, shared by every "tab" of a test.
 */
export function createAuthServer() {
  let counter = 0
  const state = {
    current: null as string | null,
    revoked: new Set<string>(),
    validAccess: new Set<string>(),
    refreshCalls: 0,
    inFlight: 0,
    maxInFlight: 0,
    reuse: [] as string[],
    /** What /auth/refresh answers instead of rotating, when set. */
    refreshFailure: null as null | 'network' | 401 | 503,
  }
  const jar = { cookie: null as string | null }

  /** A signed-in session: valid cookie and a valid access token. */
  function signIn(): string {
    counter += 1
    state.current = `refresh-${counter}`
    jar.cookie = state.current
    const access = `access-${counter}`
    state.validAccess.add(access)
    return access
  }

  /** Every access token issued so far stops working (15 minutes went by). */
  function expireAccessTokens() {
    state.validAccess.clear()
  }

  const isAuthorized = (request: Request) => {
    const header = request.headers.get('Authorization') ?? ''
    return state.validAccess.has(header.replace(/^Bearer /, ''))
  }

  const handlers: HttpHandler[] = [
    http.post(`${API}/auth/refresh`, async () => {
      state.refreshCalls += 1
      state.inFlight += 1
      state.maxInFlight = Math.max(state.maxInFlight, state.inFlight)
      try {
        const presented = jar.cookie
        // let any other refresh that is in flight reach this point too: overlap shows up as maxInFlight > 1
        for (let i = 0; i < 5; i++) await Promise.resolve()
        if (state.refreshFailure === 'network') return HttpResponse.error()
        if (state.refreshFailure === 503) {
          return HttpResponse.json(problem(503, 'Service Unavailable', 'req-503-refresh'), { status: 503 })
        }
        if (state.refreshFailure === 401 || presented === null) {
          return HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })
        }
        if (state.revoked.has(presented)) {
          state.reuse.push(presented)
          return HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })
        }
        if (presented !== state.current) {
          return HttpResponse.json(problem(401, 'Unauthorized'), { status: 401 })
        }
        state.revoked.add(presented)
        const access = signIn()
        const body: AuthResponse = { accessToken: access, tokenType: 'Bearer', expiresIn: 900, user: ADA }
        return HttpResponse.json(body)
      } finally {
        state.inFlight -= 1
      }
    }),
    http.get(`${API}/users/me`, ({ request }) =>
      isAuthorized(request)
        ? HttpResponse.json({
            ...ADA,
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

  return { state, jar, handlers, signIn, expireAccessTokens }
}

export type AuthServer = ReturnType<typeof createAuthServer>
