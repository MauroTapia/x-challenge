import { http, HttpResponse } from 'msw'
import type { TweetPage, UserProfile } from '../api/types'

export const API = 'http://localhost/api/v1'

/** Fixtures are typed with the generated contract types, so they break when the contract changes. */
export const aUser = (overrides: Partial<UserProfile> = {}): UserProfile => ({
  id: '00000000-0000-0000-0000-000000000001',
  username: 'mauro',
  displayName: 'Mauro Tapia',
  bio: '',
  createdAt: '2026-12-14T17:00:00Z',
  followersCount: 0,
  followingCount: 0,
  tweetsCount: 0,
  followedByMe: false,
  ...overrides,
})

export const handlers = [
  http.get(`${API}/users/me`, () => HttpResponse.json(aUser())),
  // Nobody has written anything unless a test says so: see handlers/tweets.ts.
  http.get(`${API}/timeline`, () => HttpResponse.json<TweetPage>({ items: [], nextCursor: null })),
  http.get(`${API}/users/:username/tweets`, () => HttpResponse.json<TweetPage>({ items: [], nextCursor: null })),
  // No session unless a test signs in: the start-up refresh of AuthProvider ends anonymous.
  http.post(`${API}/auth/refresh`, () =>
    HttpResponse.json(
      { type: 'about:blank', title: 'Unauthorized', status: 401, requestId: 'req-401-default' },
      { status: 401 },
    ),
  ),
]
