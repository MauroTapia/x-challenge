import type { Client } from 'openapi-fetch'
import { ApiError } from '../errors'
import type { paths } from '../schema'
import { tokenStore } from '../tokenStore'
import type { AuthResponse, LoginRequest, RegisterRequest } from '../types'
import { AUTH_TIMEOUT_MS, lockedWithin } from './authTimeout'
import { withAuthLock, type AuthLock } from './withAuthLock'

export type SessionUser = AuthResponse['user']

/**
 * Why a session ended (007, Q17, Q18, Q24): the user signed out here, or in another tab, or the server no longer accepts
 * it. The screens say and do different things for each.
 */
export type SessionEnd = 'logout' | 'logout-elsewhere' | 'expired'

/**
 * - `(user, null)`: on every sign-in or refresh.
 * - `(null, reason)`: the session that was open on this tab ended.
 * - `(null, null)`: a renewal found no session, and there was none on this tab, as on a start-up without a cookie.
 */
export type SessionListener = (user: SessionUser | null, reason: SessionEnd | null) => void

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
  /**
   * Opens the session of the user who signs in, or of the account just created. They hold the auth lock (007, Q4): a
   * renewal in flight, here or in another tab, finishes first, so its 401 cannot delete the cookie of the new session.
   * They throw `ApiError` if the server says no, and `AuthTimeoutError` if it does not answer in time. Never retried.
   */
  login(credentials: LoginRequest): Promise<void>
  register(account: RegisterRequest): Promise<void>
  /** Id of the user whose session is open on this tab; null if there is none. */
  userId(): string | null
  /** Ends the session open on this tab, if any: no token, user anonymous. Makes no network call. */
  end(reason: SessionEnd): void
  onChange(listener: SessionListener): () => void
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
  let current: SessionUser | null = null
  const listeners = new Set<SessionListener>()
  const emit: SessionListener = (user, reason) => listeners.forEach((listener) => listener(user, reason))

  const accept = (response: AuthResponse) => {
    tokenStore.set(response.accessToken)
    current = response.user
    emit(response.user, null)
  }

  const end = (reason: SessionEnd) => {
    tokenStore.set(null)
    if (!current) return
    current = null
    emit(null, reason)
  }

  /** The server does not accept the cookie: the session open here expired, or there was none to begin with. */
  const rejected = () => {
    if (current) return end('expired')
    tokenStore.set(null)
    emit(null, null)
  }

  async function refresh(signal: AbortSignal): Promise<AuthResponse> {
    const { data, error, response } = await client.POST('/auth/refresh', { signal })
    if (data) {
      accept(data)
      return data
    }
    if (response.status === 401) {
      rejected()
      throw new SessionExpiredError()
    }
    throw new ApiError(response.status, error)
  }

  /** Runs inside the lock, so the cookie and the token in memory always belong to the same session. */
  function open({ data, error, response }: { data?: AuthResponse; error?: unknown; response: Response }) {
    if (!data) throw new ApiError(response.status, error)
    accept(data)
  }

  return {
    refreshOnce() {
      inFlight ??= lockedWithin(lock, timeoutMs, refresh).finally(() => {
        inFlight = null
      })
      return inFlight
    },
    login: (credentials) =>
      lockedWithin(lock, timeoutMs, async (signal) =>
        open(await client.POST('/auth/login', { body: credentials, signal })),
      ),
    register: (account) =>
      lockedWithin(lock, timeoutMs, async (signal) =>
        open(await client.POST('/auth/register', { body: account, signal })),
      ),
    userId: () => current?.id ?? null,
    end,
    onChange(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
  }
}
