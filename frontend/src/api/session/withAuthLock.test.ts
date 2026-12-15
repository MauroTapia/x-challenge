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
    const request = vi.fn((_name: string, callback: () => Promise<unknown>) => callback())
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
      request: <T>(name: string, callback: () => Promise<T>) => {
        names.push(name)
        return callback()
      },
    }
    const lock = createAuthLock(locks)

    expect(await lock(async () => 42)).toBe(42)
    expect(names).toEqual(['auth-refresh'])
  })
})
