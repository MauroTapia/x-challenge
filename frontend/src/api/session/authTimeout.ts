import type { AuthLock } from './withAuthLock'

/** How long a session call may take, waiting for the lock included (007, Q23). */
export const AUTH_TIMEOUT_MS = 8000

/**
 * A session call gave up. It is a `TypeError` so that `isNetworkError`, and with it `formatApiError` and `shouldRetry`,
 * treat it as a network error.
 */
export class AuthTimeoutError extends TypeError {
  /** False if it gave up waiting for the lock: the server never saw it. True: the server may have processed it. */
  readonly sent: boolean

  constructor(sent: boolean, cause: unknown) {
    super('Session call timed out', { cause })
    this.name = 'AuthTimeoutError'
    this.sent = sent
  }
}

/**
 * Runs `call` holding `lock`, all within `timeoutMs`. `call` must pass the signal to its request: that is what ends it,
 * and with it the hold on the lock.
 */
export async function lockedWithin<T>(
  lock: AuthLock,
  timeoutMs: number,
  call: (signal: AbortSignal) => Promise<T>,
): Promise<T> {
  const signal = AbortSignal.timeout(timeoutMs)
  let sent = false
  try {
    return await lock(() => {
      sent = true
      return call(signal)
    }, signal)
  } catch (error) {
    // The signal says whether time ran out; the error, whether that is why it failed and not an answer that came first.
    if (signal.aborted && isAbort(error)) {
      throw new AuthTimeoutError(sent, error)
    }
    throw error
  }
}

/**
 * Chromium rejects a timed-out fetch with `TimeoutError`; WebKit, with `AbortError`. Only the name is read: whether a
 * `DOMException` is an `instanceof Error` depends on the environment (it is not in jsdom).
 */
function isAbort(error: unknown): boolean {
  const name = (error as { name?: unknown } | null | undefined)?.name
  return name === 'TimeoutError' || name === 'AbortError'
}
