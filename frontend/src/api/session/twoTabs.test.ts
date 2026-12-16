import { beforeEach, describe, expect, it } from 'vitest'
import { createAuthServer, type AuthServer } from '../../test/authServer'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApi } from '../client'
import { createAuthLock, type LockRequester } from './withAuthLock'

/** A LockManager shared by the "tabs" of one test, as navigator.locks is shared by the tabs of a browser. */
function fakeLockManager(): LockRequester & { held: number; maxHeld: number } {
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

describe('two tabs refreshing at the same moment (Q1, US3 scenario 3)', () => {
  let auth: AuthServer

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
    auth.signIn()
  })

  it('serialises the refreshes through the shared lock: both succeed and no token is reused', async () => {
    const locks = fakeLockManager()
    const tabA = createApi(API, { lock: createAuthLock(locks) })
    const tabB = createApi(API, { lock: createAuthLock(locks) })

    const [a, b] = await Promise.all([tabA.session.refreshOnce(), tabB.session.refreshOnce()])

    expect(auth.state.refreshCalls).toBe(2)
    expect(auth.state.maxInFlight).toBe(1)
    expect(locks.maxHeld).toBe(1)
    expect(auth.state.reuse).toEqual([])
    expect(a.accessToken).not.toBe(b.accessToken)
  })

  it('shows the reuse the lock prevents: without a shared lock the second tab presents a rotated token', async () => {
    const tabA = createApi(API, { lock: (fn) => fn() })
    const tabB = createApi(API, { lock: (fn) => fn() })

    const results = await Promise.allSettled([tabA.session.refreshOnce(), tabB.session.refreshOnce()])

    expect(auth.state.maxInFlight).toBe(2)
    expect(auth.state.reuse).toHaveLength(1)
    expect(results.map((r) => r.status).sort()).toEqual(['fulfilled', 'rejected'])
  })
})
