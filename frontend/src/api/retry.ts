import { ApiError } from './errors'

/** Constitution XIII.3: at most two automatic retries. */
export const MAX_RETRIES = 2

/** Constitution XIII.2: only transient failures. A 500 is a bug that a retry does not fix. */
const TRANSIENT_STATUSES = new Set([408, 502, 503, 504])

const BASE_DELAY_MS = 300
const MAX_DELAY_MS = 2_000

/** fetch rejects with a TypeError when the request never got a response (offline, DNS, connection reset). */
function isNetworkError(error: unknown): boolean {
  return error instanceof TypeError
}

/** TanStack Query `retry` predicate. `failureCount` is 0 on the first failure. */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (failureCount >= MAX_RETRIES) return false
  if (error instanceof ApiError) return TRANSIENT_STATUSES.has(error.status)
  return isNetworkError(error)
}

/** Exponential backoff (300 ms × 2ⁿ, capped at 2 s) with jitter in the upper half of each step. */
export function backoffDelay(failureCount: number, random: () => number): number {
  const step = Math.min(BASE_DELAY_MS * 2 ** failureCount, MAX_DELAY_MS)
  return step / 2 + (random() * step) / 2
}

/** TanStack Query `retryDelay`: it passes (failureCount, error), so the jitter source is fixed here. */
export function retryDelay(failureCount: number): number {
  return backoffDelay(failureCount, Math.random)
}

/**
 * Constitution XIII.1: spread into `useMutation` only for idempotent calls (DELETE, follow/unfollow,
 * like/unlike, logout). POST /tweets, register, login, refresh and PATCH /users/me are never retried.
 */
export const idempotentMutationRetry = { retry: shouldRetry, retryDelay } as const
