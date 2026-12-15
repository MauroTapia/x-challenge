import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { API, aUser } from '../test/handlers'
import { server } from '../test/server'
import { createApiClient } from './client'
import { tokenStore } from './tokenStore'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/

describe('api client', () => {
  const client = createApiClient(API)

  afterEach(() => tokenStore.set(null))

  it('sends the access token as a bearer header when there is a session', async () => {
    let authorization: string | null = null
    server.use(
      http.get(`${API}/users/me`, ({ request }) => {
        authorization = request.headers.get('Authorization')
        return HttpResponse.json({
          id: '00000000-0000-0000-0000-000000000001',
          username: 'mauro',
          displayName: 'Mauro',
          bio: '',
          createdAt: '2026-12-14T17:00:00Z',
          followersCount: 0,
          followingCount: 0,
          tweetsCount: 0,
          followedByMe: false,
        })
      }),
    )
    tokenStore.set('jwt-123')

    const { data } = await client.GET('/users/me')

    expect(authorization).toBe('Bearer jwt-123')
    expect(data?.username).toBe('mauro')
  })

  it('sends no Authorization header without a session', async () => {
    let authorization: string | null = 'unset'
    server.use(
      http.get(`${API}/timeline`, ({ request }) => {
        authorization = request.headers.get('Authorization')
        return HttpResponse.json({ type: 'about:blank', title: 'Unauthorized', status: 401 }, { status: 401 })
      }),
    )

    const { data, error, response } = await client.GET('/timeline')

    expect(authorization).toBeNull()
    expect(data).toBeUndefined()
    expect(response.status).toBe(401)
    expect(error?.title).toBe('Unauthorized')
  })

  it('sends a fresh X-Request-Id UUID on every request', async () => {
    const ids: (string | null)[] = []
    server.use(
      http.get(`${API}/users/me`, ({ request }) => {
        ids.push(request.headers.get('X-Request-Id'))
        return HttpResponse.json(aUser())
      }),
    )

    await client.GET('/users/me')
    await client.GET('/users/me')

    expect(ids).toHaveLength(2)
    for (const id of ids) {
      expect(id).toMatch(UUID)
    }
    expect(ids[0]).not.toBe(ids[1])
  })

  it('sends X-Request-Id on /auth/* requests too', async () => {
    let id: string | null = null
    server.use(
      http.post(`${API}/auth/logout`, ({ request }) => {
        id = request.headers.get('X-Request-Id')
        return new HttpResponse(null, { status: 204 })
      }),
    )

    await client.POST('/auth/logout')

    expect(id).toMatch(UUID)
  })

  it.each([
    ['/auth/login', () => client.POST('/auth/login', { body: { email: 'a@b.c', password: 'secret123' } })],
    ['/auth/refresh', () => client.POST('/auth/refresh')],
    ['/auth/logout', () => client.POST('/auth/logout')],
  ] as const)('never sends the bearer to %s, even with a session', async (path, call) => {
    let authorization: string | null = 'unset'
    server.use(
      http.post(`${API}${path}`, ({ request }) => {
        authorization = request.headers.get('Authorization')
        return new HttpResponse(null, { status: 204 })
      }),
    )
    tokenStore.set('jwt-123')

    await call()

    expect(authorization).toBeNull()
  })
})
