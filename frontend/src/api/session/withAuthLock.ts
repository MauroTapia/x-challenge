/**
 * Serialises refresh and logout across tabs (research R12, Q1, Q15). With the Web Locks API every tab queues on
 * the same named lock, so a rotated refresh token is never presented twice. Without it (old browsers) the lock
 * only covers this tab, and a warning says so once.
 *
 * A caller can bring a signal to stop waiting (007, Q23). It only ends the wait: once `fn` is running it holds the
 * lock until it settles, so passing the same signal to its request is what makes it finish early.
 */

export const AUTH_LOCK_NAME = 'auth-refresh'

/** The part of `LockManager` we use; injectable so tests can share one between two "tabs". */
export interface LockRequester {
  request<T>(name: string, options: { signal?: AbortSignal }, callback: () => Promise<T>): Promise<T>
}

export type AuthLock = <T>(fn: () => Promise<T>, signal?: AbortSignal) => Promise<T>

/** A lock on top of `locks`; falls back to an in-tab mutex when `locks` is undefined. */
export function createAuthLock(locks?: LockRequester): AuthLock {
  if (locks) {
    return (fn, signal) => locks.request(AUTH_LOCK_NAME, signal ? { signal } : {}, () => fn())
  }
  return inTabMutex
}

let tail: Promise<unknown> = Promise.resolve()
let warned = false

function inTabMutex<T>(fn: () => Promise<T>, signal?: AbortSignal): Promise<T> {
  if (!warned) {
    warned = true
    console.warn(
      'navigator.locks is not available: auth refresh is serialised in this tab only. ' +
        'Two tabs refreshing at once may sign you out.',
    )
  }
  const turn = tail
  const result = waitUnlessAborted(turn, signal).then(() => fn())
  // The next caller waits for `turn` as well: if this one gives up, whoever holds the lock still holds it.
  tail = turn.then(() => result).catch(() => undefined)
  return result
}

/** Settles with `turn`, or rejects with the signal's reason if it aborts first. `turn` never rejects. */
function waitUnlessAborted(turn: Promise<unknown>, signal?: AbortSignal): Promise<unknown> {
  if (!signal) return turn
  return new Promise((resolve, reject) => {
    const giveUp = () => reject(signal.reason)
    if (signal.aborted) return giveUp()
    signal.addEventListener('abort', giveUp, { once: true })
    void turn.then(() => {
      signal.removeEventListener('abort', giveUp)
      resolve(undefined)
    })
  })
}

/** Runs `fn` holding the auth lock. Reads `navigator.locks` on every call. */
export function withAuthLock<T>(fn: () => Promise<T>, signal?: AbortSignal): Promise<T> {
  const locks = globalThis.navigator?.locks as LockRequester | undefined
  return createAuthLock(locks)(fn, signal)
}
