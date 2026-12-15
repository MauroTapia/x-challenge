import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { API } from '../test/handlers'
import { server } from '../test/server'
import { ApiError } from './errors'
import { createQueryClient } from './queryClient'
import { idempotentMutationRetry, shouldRetry } from './retry'

/** Fetches like a query function will: non-2xx responses become ApiError. */
async function getJson(path: string) {
  const response = await fetch(`${API}${path}`)
  if (!response.ok) throw new ApiError(response.status)
  return response.json()
}

function countingHandler(path: string, statuses: number[]) {
  let calls = 0
  server.use(
    http.get(`${API}${path}`, () => {
      const status = statuses[Math.min(calls, statuses.length - 1)]
      calls++
      return status === 200
        ? HttpResponse.json({ ok: true })
        : HttpResponse.json({ type: 'about:blank', title: 'Error', status, requestId: 'r-12345678' }, { status })
    }),
  )
  return () => calls
}

describe('createQueryClient (constitution XIII.1)', () => {
  it('retries queries with shouldRetry and never retries mutations by default', () => {
    const defaults = createQueryClient().getDefaultOptions()

    expect(defaults.queries?.retry).toBe(shouldRetry)
    expect(defaults.mutations?.retry).toBe(false)
  })

  it('offers an opt-in retry config for idempotent mutations only', () => {
    expect(idempotentMutationRetry.retry).toBe(shouldRetry)
    expect(typeof idempotentMutationRetry.retryDelay).toBe('function')
  })

  it('recovers from a transient 503 by retrying the query', async () => {
    const calls = countingHandler('/timeline', [503, 200])
    const client = createQueryClient()

    const data = await client.fetchQuery({ queryKey: ['t1'], queryFn: () => getJson('/timeline'), retryDelay: 0 })

    expect(data).toEqual({ ok: true })
    expect(calls()).toBe(2)
  })

  it('does not retry a 404, and gives up after two retries on a persistent 503', async () => {
    const notFoundCalls = countingHandler('/users/ghost', [404])
    const client = createQueryClient()

    await expect(
      client.fetchQuery({ queryKey: ['t2'], queryFn: () => getJson('/users/ghost'), retryDelay: 0 }),
    ).rejects.toBeInstanceOf(ApiError)
    expect(notFoundCalls()).toBe(1)

    const unavailableCalls = countingHandler('/timeline', [503])
    await expect(
      client.fetchQuery({ queryKey: ['t3'], queryFn: () => getJson('/timeline'), retryDelay: 0 }),
    ).rejects.toBeInstanceOf(ApiError)
    expect(unavailableCalls()).toBe(3)
  })
})
