import { http, HttpResponse, type HttpHandler } from 'msw'
import type { UserPage, UserProfile } from '../api/types'
import { ADA, problem, type AuthServer } from './authServer'
import { API, aUser } from './handlers'

/**
 * In-memory stand-in for the users and social backend, on top of the session of `auth`: who follows whom is kept, so
 * what a test reads after a follow is what the server would say.
 */
export function createUsersServer(auth: AuthServer, { pageSize = 20 }: { pageSize?: number } = {}) {
  const users = new Map<string, UserProfile>()
  /** `follower>followed`, newest last. */
  const follows = new Set<string>()
  /** `METHOD /path?query` of every request, in order. */
  const calls: string[] = []
  const failures: { call: string; status: number }[] = []

  const add = (user: Partial<UserProfile> & { username: string }) =>
    users.set(user.username.toLowerCase(), aUser({ id: `id-${user.username}`, displayName: user.username, ...user }))
  add(ADA)

  const viewer = (request: Request) => {
    const token = (request.headers.get('Authorization') ?? '').replace(/^Bearer /, '')
    return auth.state.validAccess.has(token) ? auth.state.currentUser.username : null
  }

  const followersOf = (name: string) => [...follows].filter((f) => f.endsWith(`>${name}`)).map((f) => f.split('>')[0]!)
  const followedBy = (name: string) => [...follows].filter((f) => f.startsWith(`${name}>`)).map((f) => f.split('>')[1]!)

  const profile = (user: UserProfile, me: string | null): UserProfile => ({
    ...user,
    followersCount: followersOf(user.username).length,
    followingCount: followedBy(user.username).length,
    followedByMe: me !== null && follows.has(`${me}>${user.username}`),
  })

  /** As the contract says: `UserSummary` items, without `followedByMe`. The cursor is opaque to the client. */
  function page(request: Request, found: UserProfile[]) {
    const start = Number((new URL(request.url).searchParams.get('cursor') ?? 'c0').slice(1))
    const items = found.slice(start, start + pageSize)
    const end = start + pageSize
    const body: UserPage = {
      items: items.map(({ id, username, displayName }) => ({ id, username, displayName })),
      nextCursor: end < found.length ? `c${end}` : null,
    }
    return HttpResponse.json(body)
  }

  const fail = (status: number, title = `Status ${status}`) => HttpResponse.json(problem(status, title), { status })

  /** Records the call, and answers with the failure that a test queued for it, if any. */
  function received(request: Request) {
    const { pathname, search } = new URL(request.url)
    const call = `${request.method} ${pathname.replace('/api/v1', '')}`
    calls.push(call + search)
    const index = failures.findIndex((failure) => failure.call === call)
    return index < 0 ? null : fail(failures.splice(index, 1)[0]!.status)
  }

  const find = (username: unknown) => users.get(String(username).toLowerCase())

  const changeFollow =
    (change: (follow: string) => void) =>
    ({ request, params }: { request: Request; params: Record<string, unknown> }) => {
      const failure = received(request)
      if (failure) return failure
      const me = viewer(request)
      const user = find(params.username)
      if (!me) return fail(401)
      if (!user) return fail(404)
      change(`${me}>${user.username}`)
      return new HttpResponse(null, { status: 204 })
    }

  const followList =
    (names: (username: string) => string[]) =>
    ({ request, params }: { request: Request; params: Record<string, unknown> }) => {
      const failure = received(request)
      if (failure) return failure
      const user = find(params.username)
      return user
        ? page(
            request,
            names(user.username)
              .reverse()
              .map((name) => find(name)!),
          )
        : fail(404)
    }

  const handlers: HttpHandler[] = [
    http.patch<never, { bio: string }>(`${API}/users/me`, async ({ request }) => {
      const failure = received(request)
      if (failure) return failure
      const me = viewer(request)
      if (!me) return fail(401)
      const user = find(me)!
      user.bio = (await request.json()).bio.trim()
      return HttpResponse.json(profile(user, me))
    }),
    http.get(`${API}/users`, ({ request }) => {
      const failure = received(request)
      if (failure) return failure
      const text = (new URL(request.url).searchParams.get('q') ?? '').trim().toLowerCase()
      return page(
        request,
        [...users.values()].filter((user) => `${user.username}\n${user.displayName}`.toLowerCase().includes(text)),
      )
    }),
    http.post(
      `${API}/users/:username/follow`,
      changeFollow((follow) => void follows.add(follow)),
    ),
    http.delete(
      `${API}/users/:username/follow`,
      changeFollow((follow) => void follows.delete(follow)),
    ),
    http.get(`${API}/users/:username/followers`, followList(followersOf)),
    http.get(`${API}/users/:username/following`, followList(followedBy)),
    http.get(`${API}/users/:username`, ({ request, params }) => {
      if (params.username === 'me') return undefined // the auth server answers it
      const failure = received(request)
      if (failure) return failure
      const user = find(params.username)
      return user ? HttpResponse.json(profile(user, viewer(request))) : fail(404)
    }),
  ]

  return {
    handlers,
    calls,
    add,
    follow: (follower: string, followed: string) => follows.add(`${follower}>${followed}`),
    /** The next `METHOD /path` answers `status`. */
    failNext: (call: string, status: number) => failures.push({ call, status }),
  }
}

export type UsersServer = ReturnType<typeof createUsersServer>
