import { describe, expect, it } from 'vitest'
import { ApiError } from './errors'
import { backoffDelay, MAX_RETRIES, retryDelay, shouldRetry } from './retry'

const networkError = new TypeError('Failed to fetch')

describe('shouldRetry (constitution XIII.2, XIII.3)', () => {
  it.each([408, 502, 503, 504])('retries a transient %i', (status) => {
    expect(shouldRetry(0, new ApiError(status))).toBe(true)
  })

  it('retries a network failure', () => {
    expect(shouldRetry(0, networkError)).toBe(true)
  })

  it.each([400, 401, 403, 404, 409, 422, 429, 500, 501])('never retries %i', (status) => {
    expect(shouldRetry(0, new ApiError(status))).toBe(false)
  })

  it('never retries an unknown error, such as a bug in our own code', () => {
    expect(shouldRetry(0, new Error('undefined is not a function'))).toBe(false)
  })

  it(`stops after ${MAX_RETRIES} retries`, () => {
    expect(MAX_RETRIES).toBe(2)
    expect(shouldRetry(0, networkError)).toBe(true)
    expect(shouldRetry(1, networkError)).toBe(true)
    expect(shouldRetry(2, networkError)).toBe(false)
  })
})

describe('backoffDelay / retryDelay', () => {
  it('backs off exponentially from 300 ms, with jitter in the upper half of each step', () => {
    expect(backoffDelay(0, () => 0)).toBe(150)
    expect(backoffDelay(0, () => 1)).toBe(300)
    expect(backoffDelay(1, () => 1)).toBe(600)
    expect(backoffDelay(2, () => 1)).toBe(1200)
  })

  it('caps the delay at 2 s', () => {
    expect(backoffDelay(3, () => 1)).toBe(2000)
    expect(backoffDelay(10, () => 1)).toBe(2000)
  })

  it('uses random jitter when TanStack calls it, staying inside the step', () => {
    for (let i = 0; i < 20; i++) {
      const delay = retryDelay(1)
      expect(delay).toBeGreaterThanOrEqual(300)
      expect(delay).toBeLessThanOrEqual(600)
    }
  })
})
