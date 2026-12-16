import { describe, expect, it } from 'vitest'
import { ApiError, isNetworkError } from './errors'
import { AuthTimeoutError } from './session/authTimeout'
import { SessionExpiredError } from './session/refreshCoordinator'

describe('isNetworkError', () => {
  it.each([
    ['a fetch that got no answer', new TypeError('Failed to fetch')],
    ['a session call that gave up', new AuthTimeoutError(true, undefined)],
  ])('is true for %s', (_case, error) => {
    expect(isNetworkError(error)).toBe(true)
  })

  it.each([
    ['an answer from the server', new ApiError(503)],
    ['an expired session', new SessionExpiredError()],
    ['any other error', new Error('boom')],
    ['something that is not an error', 'Failed to fetch'],
  ])('is false for %s', (_case, error) => {
    expect(isNetworkError(error)).toBe(false)
  })
})
