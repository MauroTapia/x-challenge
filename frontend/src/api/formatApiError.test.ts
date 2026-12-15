import { describe, expect, it } from 'vitest'
import { ApiError } from './errors'
import { formatApiError, GENERIC_ERROR, NETWORK_ERROR } from './formatApiError'
import type { Problem } from './types'

const problem = (overrides: Partial<Problem> = {}): Problem => ({
  type: 'about:blank',
  title: 'Unauthorized',
  status: 401,
  requestId: '3f1c9a2e-7b4d-4c1e-9a55-0d2f6b8e1a77',
  ...overrides,
})

describe('formatApiError', () => {
  it('shows the Problem detail and its request id', () => {
    const error = new ApiError(401, problem({ detail: 'Invalid email or password' }))

    expect(formatApiError(error)).toBe('Invalid email or password (id: 3f1c9a2e-7b4d-4c1e-9a55-0d2f6b8e1a77)')
  })

  it('falls back to the Problem title when there is no detail', () => {
    const error = new ApiError(409, problem({ title: 'Conflict', status: 409 }))

    expect(formatApiError(error)).toBe('Conflict (id: 3f1c9a2e-7b4d-4c1e-9a55-0d2f6b8e1a77)')
  })

  it('shows a generic message and no id when the response had no Problem', () => {
    expect(formatApiError(new ApiError(502))).toBe(GENERIC_ERROR)
    expect(formatApiError(new ApiError(502))).not.toContain('id:')
  })

  it('shows a connection message for a network failure', () => {
    expect(formatApiError(new TypeError('Failed to fetch'))).toBe(NETWORK_ERROR)
  })

  it('shows the generic message for anything else', () => {
    expect(formatApiError(new Error('boom'))).toBe(GENERIC_ERROR)
    expect(formatApiError('boom')).toBe(GENERIC_ERROR)
  })

  it('shows the generic message when the error body is not a Problem (an HTML page from a proxy)', () => {
    const fromProxy = new ApiError(504, '<html>504 Gateway Time-out</html>' as unknown as Problem)

    expect(formatApiError(fromProxy)).toBe(GENERIC_ERROR)
  })
})
