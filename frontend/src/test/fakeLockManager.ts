import type { LockRequester } from '../api/session/withAuthLock'

/** A LockManager shared by the "tabs" of one test, as navigator.locks is shared by the tabs of a browser. */
export function fakeLockManager(): LockRequester & { held: number; maxHeld: number } {
  let tail: Promise<unknown> = Promise.resolve()
  const manager = {
    held: 0,
    maxHeld: 0,
    request<T>(_name: string, _options: object, callback: () => Promise<T>): Promise<T> {
      const run = tail.then(async () => {
        manager.held += 1
        manager.maxHeld = Math.max(manager.maxHeld, manager.held)
        try {
          return await callback()
        } finally {
          manager.held -= 1
        }
      })
      tail = run.catch(() => undefined)
      return run
    },
  }
  return manager
}
