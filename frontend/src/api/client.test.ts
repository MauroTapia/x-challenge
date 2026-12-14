import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { API } from '../test/handlers'
import { server } from '../test/server'
import { createApiClient } from './client'
import { tokenStore } from './tokenStore'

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
})
