import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApiClient } from '../client'
import { ApiError } from '../errors'
import { tokenStore } from '../tokenStore'
import { logout } from './logout'

const lockEvents: string[] = []

vi.mock('./withAuthLock', () => ({
  withAuthLock: async <T>(fn: () => Promise<T>) => {
    lockEvents.push('lock:acquired')
    try {
      return await fn()
    } finally {
      lockEvents.push('lock:released')
    }
  },
}))

function nextAuthMessage() {
  const channel = new BroadcastChannel('auth')
  return new Promise<unknown>((resolve) => {
    channel.onmessage = (event) => {
      resolve(event.data)
      channel.close()
    }
  })
}

describe('logout', () => {
  const client = createApiClient(API)

  afterEach(() => {
    lockEvents.length = 0
    tokenStore.set(null)
  })

  it('calls /auth/logout and clears the token while holding the auth lock', async () => {
    server.use(
      http.post(`${API}/auth/logout`, () => {
        lockEvents.push('POST /auth/logout')
        return new HttpResponse(null, { status: 204 })
      }),
    )
    tokenStore.set('jwt-123')

    await logout(client)

    expect(lockEvents).toEqual(['lock:acquired', 'POST /auth/logout', 'lock:released'])
    expect(tokenStore.get()).toBeNull()
  })

  it('tells the other tabs with a logout message on the auth channel', async () => {
    server.use(http.post(`${API}/auth/logout`, () => new HttpResponse(null, { status: 204 })))
    const message = nextAuthMessage()

    await logout(client)

    expect(await message).toEqual({ type: 'logout' })
  })

  it('still signs this tab out and tells the others when the server fails, then reports the error', async () => {
    server.use(
      http.post(`${API}/auth/logout`, () =>
        HttpResponse.json(
          { type: 'about:blank', title: 'Internal Server Error', status: 500, requestId: 'req-12345678' },
          { status: 500 },
        ),
      ),
    )
    tokenStore.set('jwt-123')
    const message = nextAuthMessage()

    await expect(logout(client)).rejects.toBeInstanceOf(ApiError)

    expect(tokenStore.get()).toBeNull()
    expect(await message).toEqual({ type: 'logout' })
  })

  it('still signs this tab out when the network fails', async () => {
    server.use(http.post(`${API}/auth/logout`, () => HttpResponse.error()))
    tokenStore.set('jwt-123')

    await expect(logout(client)).rejects.toBeInstanceOf(TypeError)

    expect(tokenStore.get()).toBeNull()
  })
})
