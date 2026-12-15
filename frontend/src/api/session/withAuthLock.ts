/**
 * Serialises refresh and logout across tabs (research R12, Q1, Q15). With the Web Locks API every tab queues on
 * the same named lock, so a rotated refresh token is never presented twice. Without it (old browsers) the lock
 * only covers this tab, and a warning says so once.
 */

export const AUTH_LOCK_NAME = 'auth-refresh'

/** The part of `LockManager` we use; injectable so tests can share one between two "tabs". */
export interface LockRequester {
  request<T>(name: string, callback: () => Promise<T>): Promise<T>
}

export type AuthLock = <T>(fn: () => Promise<T>) => Promise<T>

/** A lock on top of `locks`; falls back to an in-tab mutex when `locks` is undefined. */
export function createAuthLock(locks?: LockRequester): AuthLock {
  if (locks) {
    return (fn) => locks.request(AUTH_LOCK_NAME, () => fn())
  }
  return inTabMutex
}

let tail: Promise<unknown> = Promise.resolve()
let warned = false

function inTabMutex<T>(fn: () => Promise<T>): Promise<T> {
  if (!warned) {
    warned = true
    console.warn(
      'navigator.locks is not available: auth refresh is serialised in this tab only. ' +
        'Two tabs refreshing at once may sign you out.',
    )
  }
  const result = tail.then(() => fn())
  tail = result.catch(() => undefined)
  return result
}

/** Runs `fn` holding the auth lock. Reads `navigator.locks` on every call. */
export function withAuthLock<T>(fn: () => Promise<T>): Promise<T> {
  const locks = globalThis.navigator?.locks as LockRequester | undefined
  return createAuthLock(locks)(fn)
}
