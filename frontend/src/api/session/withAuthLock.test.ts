import { afterEach, describe, expect, it, vi } from 'vitest'

// Fresh module per test: the fallback mutex and its "warn once" flag are module state.
async function load() {
  vi.resetModules()
  return import('./withAuthLock')
}

function deferred() {
  let resolve!: () => void
  const promise = new Promise<void>((r) => (resolve = r))
  return { promise, resolve }
}

describe('withAuthLock', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('runs the callback inside navigator.locks.request("auth-refresh") when the Web Locks API exists', async () => {
    const request = vi.fn((_name: string, _options: object, callback: () => Promise<unknown>) => callback())
    vi.stubGlobal('navigator', { locks: { request } })
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const { withAuthLock } = await load()

    const result = await withAuthLock(async () => 'refreshed')

    expect(result).toBe('refreshed')
    expect(request).toHaveBeenCalledOnce()
    expect(request.mock.calls[0]?.[0]).toBe('auth-refresh')
    expect(warn).not.toHaveBeenCalled()
  })

  it('serialises two calls in the tab when the Web Locks API is missing', async () => {
    vi.stubGlobal('navigator', {})
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    const { withAuthLock } = await load()
    const events: string[] = []
    const first = deferred()

    const a = withAuthLock(async () => {
      events.push('a:start')
      await first.promise
      events.push('a:end')
      return 'a'
    })
    const b = withAuthLock(async () => {
      events.push('b:start')
      return 'b'
    })
    await Promise.resolve()
    await Promise.resolve()
    expect(events).toEqual(['a:start'])

    first.resolve()

    expect(await Promise.all([a, b])).toEqual(['a', 'b'])
    expect(events).toEqual(['a:start', 'a:end', 'b:start'])
  })

  it('releases the in-tab lock when a callback fails', async () => {
    vi.stubGlobal('navigator', {})
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    const { withAuthLock } = await load()

    const failed = withAuthLock(async () => {
      throw new Error('refresh failed')
    })
    const next = withAuthLock(async () => 'next')

    await expect(failed).rejects.toThrow('refresh failed')
    await expect(next).resolves.toBe('next')
  })

  it('warns once that cross-tab locking is unavailable', async () => {
    vi.stubGlobal('navigator', {})
    const warn = vi.spyOn(console, 'warn').mockImplementation(() => {})
    const { withAuthLock } = await load()

    await withAuthLock(async () => undefined)
    await withAuthLock(async () => undefined)
    await withAuthLock(async () => undefined)

    expect(warn).toHaveBeenCalledOnce()
    expect(String(warn.mock.calls[0]?.[0])).toMatch(/navigator\.locks/)
  })

  it('serialises calls through an injected lock manager (two tabs share it)', async () => {
    const { createAuthLock } = await load()
    const names: string[] = []
    const locks = {
      request: <T>(name: string, _options: { signal?: AbortSignal }, callback: () => Promise<T>) => {
        names.push(name)
        return callback()
      },
    }
    const lock = createAuthLock(locks)

    expect(await lock(async () => 42)).toBe(42)
    expect(names).toEqual(['auth-refresh'])
  })

  describe('with a signal (007, Q23)', () => {
    it('hands it to the Web Locks API, which rejects a caller that is still waiting', async () => {
      const request = vi.fn(
        (_name: string, options: { signal?: AbortSignal }) =>
          new Promise((_resolve, reject) =>
            options.signal?.addEventListener('abort', () => reject(options.signal?.reason)),
          ),
      )
      vi.stubGlobal('navigator', { locks: { request } })
      const { withAuthLock } = await load()
      const controller = new AbortController()
      const callback = vi.fn(async () => undefined)

      const waiting = withAuthLock(callback, controller.signal)
      controller.abort(new Error('too long'))

      await expect(waiting).rejects.toThrow('too long')
      expect(request.mock.calls[0]?.[1]).toEqual({ signal: controller.signal })
      expect(callback).not.toHaveBeenCalled()
    })

    async function loadInTab() {
      vi.stubGlobal('navigator', {})
      vi.spyOn(console, 'warn').mockImplementation(() => {})
      return load()
    }

    it('rejects a caller waiting for the in-tab lock, and the next one still waits its turn', async () => {
      const { withAuthLock } = await loadInTab()
      const events: string[] = []
      const holder = deferred()
      const controller = new AbortController()

      const a = withAuthLock(async () => {
        await holder.promise
        events.push('a:end')
      })
      const b = withAuthLock(async () => events.push('b'), controller.signal)
      const c = withAuthLock(async () => events.push('c'))
      controller.abort(new Error('too long'))

      await expect(b).rejects.toThrow('too long')
      expect(events).toEqual([])
      holder.resolve()
      await Promise.all([a, c])
      expect(events).toEqual(['a:end', 'c'])
    })

    it('never runs the callback when the signal was already aborted', async () => {
      const { withAuthLock } = await loadInTab()
      const callback = vi.fn(async () => undefined)

      await expect(withAuthLock(callback, AbortSignal.abort(new Error('too long')))).rejects.toThrow('too long')

      expect(callback).not.toHaveBeenCalled()
    })

    it('rejects an already aborted signal at once, as Web Locks does, even while someone else holds the lock', async () => {
      const { withAuthLock } = await loadInTab()
      const holder = deferred()
      const callback = vi.fn(async () => undefined)
      const held = withAuthLock(() => holder.promise)

      // the lock is never released before this settles: waiting for a turn would hang the test
      await expect(withAuthLock(callback, AbortSignal.abort(new Error('too long')))).rejects.toThrow('too long')

      expect(callback).not.toHaveBeenCalled()
      holder.resolve()
      await held
    })

    it('does not release the lock while the callback that holds it is still running', async () => {
      const { withAuthLock } = await loadInTab()
      const events: string[] = []
      const holder = deferred()
      const controller = new AbortController()

      const a = withAuthLock(async () => {
        events.push('a:start')
        await holder.promise
        events.push('a:end')
      }, controller.signal)
      const b = withAuthLock(async () => events.push('b'))
      await vi.waitFor(() => expect(events).toEqual(['a:start']))
      controller.abort(new Error('too long'))
      for (let i = 0; i < 10; i++) await Promise.resolve() // enough turns for b to start, if it could

      expect(events).toEqual(['a:start'])
      holder.resolve()
      await Promise.all([a, b])
      expect(events).toEqual(['a:start', 'a:end', 'b'])
    })
  })
})
