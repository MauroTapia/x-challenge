import type { Client } from 'openapi-fetch'
import { ApiError } from '../errors'
import type { paths } from '../schema'
import { tokenStore } from '../tokenStore'
import type { AuthResponse, LoginRequest, RegisterRequest } from '../types'
import { AUTH_TIMEOUT_MS, lockedWithin } from './authTimeout'
import { broadcastLogout } from './broadcast'
import { closeSessionOnServer, wait, type Wait } from './logout'
import { pendingLogout } from './pendingLogout'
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
  /**
   * Signs out (007, Q8, Q16). This tab and the others, at once; then the server, with retries. Rejects if the server could
   * not be told: the logout stays pending, and the next renewal in this browser finishes it instead of opening the
   * session again. Can be called again, with no session open here.
   */
  logout(): Promise<void>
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
  /** How to wait between retries; tests skip it. */
  wait?: Wait
}

export function createRefreshCoordinator(
  client: Client<paths>,
  { lock = withAuthLock, timeoutMs = AUTH_TIMEOUT_MS, wait: pause = wait }: SessionOptions = {},
): RefreshCoordinator {
  let inFlight: Promise<AuthResponse> | null = null
  /** Undefined until something says whether there is a session: a login, a renewal. */
  let current: SessionUser | null | undefined
  /** How many times this tab was told that its session ended, even while it did not know if it had one. */
  let endings = 0
  const listeners = new Set<SessionListener>()
  const emit: SessionListener = (user, reason) => listeners.forEach((listener) => listener(user, reason))

  const accept = (response: AuthResponse) => {
    tokenStore.set(response.accessToken)
    current = response.user
    emit(response.user, null)
  }

  const end = (reason: SessionEnd) => {
    tokenStore.set(null)
    endings += 1
    if (!current) return
    current = null
    emit(null, reason)
  }

  /** The server does not accept the cookie: the session open here expired, or there was none to begin with. */
  const rejected = () => {
    if (current) return end('expired')
    tokenStore.set(null)
    current = null
    emit(null, null)
  }

  /**
   * `endingsBefore`: the endings there had been when the renewal was asked for. If there was another one since, the user
   * signed out, here or in another tab, while this waited for the lock or for the answer. The renewal is about a session
   * that is over, so it must neither open it again nor say why it ended.
   */
  async function refresh(signal: AbortSignal, endingsBefore: number): Promise<AuthResponse> {
    const stopIfSignedOut = () => {
      if (endings === endingsBefore) return
      if (current === undefined) rejected() // the start-up: nobody has told the listeners anything yet
      throw new SessionExpiredError()
    }
    stopIfSignedOut()
    if (pendingLogout.exists()) {
      // Someone signed out and the page went away before the server knew: the cookie must not open that session again.
      // If this fails, it is thrown like any other failed renewal, and the logout stays pending.
      await closeSession(signal)
      rejected()
      throw new SessionExpiredError()
    }
    const { data, error, response } = await client.POST('/auth/refresh', { signal })
    stopIfSignedOut()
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

  /** Closes the session of the cookie. Runs inside the lock. */
  async function closeSession(signal: AbortSignal) {
    await closeSessionOnServer(client, signal, pause)
    pendingLogout.clear()
  }

  /** Runs inside the lock, so the cookie and the token in memory always belong to the same session. */
  function open({ data, error, response }: { data?: AuthResponse; error?: unknown; response: Response }) {
    if (!data) throw new ApiError(response.status, error)
    pendingLogout.clear() // the cookie is now the one of this session, which nobody has asked to close
    accept(data)
  }

  return {
    refreshOnce() {
      if (!inFlight) {
        const endingsBefore = endings
        inFlight = lockedWithin(lock, timeoutMs, (signal) => refresh(signal, endingsBefore)).finally(() => {
          inFlight = null
        })
      }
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
    async logout() {
      pendingLogout.mark()
      end('logout')
      broadcastLogout()
      await lockedWithin(lock, timeoutMs, async (signal) => {
        try {
          await closeSession(signal)
        } finally {
          // Again, before anyone else gets the lock: a tab that started after the first one may have renewed the session
          // before this call got its turn.
          broadcastLogout()
        }
      })
    },
    userId: () => current?.id ?? null,
    end,
    onChange(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
  }
}
