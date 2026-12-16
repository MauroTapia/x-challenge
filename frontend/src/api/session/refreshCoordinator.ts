import type { Client } from 'openapi-fetch'
import { ApiError } from '../errors'
import type { paths } from '../schema'
import { tokenStore } from '../tokenStore'
import type { AuthResponse } from '../types'
import { AUTH_TIMEOUT_MS, lockedWithin } from './authTimeout'
import { withAuthLock, type AuthLock } from './withAuthLock'

export type SessionUser = AuthResponse['user']

/** The refresh cookie was missing, unknown, expired or revoked: the user has to sign in again (Q17). */
export class SessionExpiredError extends Error {
  constructor() {
    super('Session expired')
    this.name = 'SessionExpiredError'
  }
}

/**
 * The tab's session (research R12): the in-memory access token plus who is signed in. Every refresh goes
 * through `refreshOnce()`, which keeps one call in flight per tab and runs it inside the cross-tab auth lock,
 * so a refresh token is never presented twice (Q1, XIII.4).
 */
export interface RefreshCoordinator {
  /** 200: stores the new access token and announces the user. 401: clears the session and throws
   * `SessionExpiredError`. Network error or 5xx: rethrown, session kept (Q17). So is an `AuthTimeoutError`, when there
   * is no answer in time (007, Q23). */
  refreshOnce(): Promise<AuthResponse>
  /** Starts a session from a login or register response. */
  accept(response: AuthResponse): void
  /** Ends the session in this tab: no token, user anonymous. */
  expire(): void
  /** Called with the user on every sign-in or refresh, and with null when the session ends. */
  onChange(listener: (user: SessionUser | null) => void): () => void
}

export interface SessionOptions {
  lock?: AuthLock
  /** Limit of each session call; tests use a short one. */
  timeoutMs?: number
}

export function createRefreshCoordinator(
  client: Client<paths>,
  { lock = withAuthLock, timeoutMs = AUTH_TIMEOUT_MS }: SessionOptions = {},
): RefreshCoordinator {
  let inFlight: Promise<AuthResponse> | null = null
  const listeners = new Set<(user: SessionUser | null) => void>()
  const emit = (user: SessionUser | null) => listeners.forEach((listener) => listener(user))

  const accept = (response: AuthResponse) => {
    tokenStore.set(response.accessToken)
    emit(response.user)
  }

  const expire = () => {
    tokenStore.set(null)
    emit(null)
  }

  async function refresh(signal: AbortSignal): Promise<AuthResponse> {
    const { data, error, response } = await client.POST('/auth/refresh', { signal })
    if (data) {
      accept(data)
      return data
    }
    if (response.status === 401) {
      expire()
      throw new SessionExpiredError()
    }
    throw new ApiError(response.status, error)
  }

  return {
    refreshOnce() {
      inFlight ??= lockedWithin(lock, timeoutMs, refresh).finally(() => {
        inFlight = null
      })
      return inFlight
    },
    accept,
    expire,
    onChange(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
  }
}
