import { QueryClient } from '@tanstack/react-query'
import { retryDelay, shouldRetry } from './retry'

/**
 * App-wide TanStack Query defaults (constitution XIII). Queries are GETs, so they retry transient failures.
 * Mutations never retry unless the call opts in with `idempotentMutationRetry`.
 */
export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: shouldRetry, retryDelay, staleTime: 30_000 },
      mutations: { retry: false },
    },
  })
}
