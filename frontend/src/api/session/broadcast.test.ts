import { afterEach, describe, expect, it, vi } from 'vitest'
import { tokenStore } from '../tokenStore'
import { broadcastLogout, listenForLogout } from './broadcast'

/** Resolves after the message has been delivered to every listener of the channel. */
function post(message: unknown) {
  const sender = new BroadcastChannel('auth')
  const probe = new BroadcastChannel('auth')
  const delivered = new Promise<void>((resolve) => {
    probe.onmessage = () => {
      probe.close()
      resolve()
    }
  })
  sender.postMessage(message)
  sender.close()
  return delivered
}

describe('auth broadcast listener', () => {
  const stops: (() => void)[] = []

  afterEach(() => {
    stops.splice(0).forEach((stop) => stop())
    tokenStore.set(null)
    vi.restoreAllMocks()
  })

  it('clears the token and signs the tab out on a logout message, with no network call', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
    const onLogout = vi.fn(() => {
      expect(tokenStore.get()).toBeNull() // token already gone when the app hears about it
    })
    stops.push(listenForLogout(onLogout))
    tokenStore.set('jwt-123')

    await post({ type: 'logout' })

    expect(onLogout).toHaveBeenCalledOnce()
    expect(tokenStore.get()).toBeNull()
    expect(fetchSpy).not.toHaveBeenCalled()
  })

  it.each([{ type: 'login' }, { type: 'refresh' }, 'logout', null, { kind: 'logout' }])(
    'ignores other messages: %j',
    async (message) => {
      const onLogout = vi.fn()
      stops.push(listenForLogout(onLogout))
      tokenStore.set('jwt-123')

      await post(message)

      expect(onLogout).not.toHaveBeenCalled()
      expect(tokenStore.get()).toBe('jwt-123')
    },
  )

  it('stops listening when unsubscribed', async () => {
    const onLogout = vi.fn()
    listenForLogout(onLogout)()

    await post({ type: 'logout' })

    expect(onLogout).not.toHaveBeenCalled()
  })

  it('delivers broadcastLogout to listeners, including one in the same tab (harmless: it clears again)', async () => {
    // BroadcastChannel skips only the posting channel object, and broadcastLogout opens its own.
    const onLogout = vi.fn()
    stops.push(listenForLogout(onLogout))

    broadcastLogout()
    await post({ type: 'noise' })

    expect(onLogout).toHaveBeenCalledOnce()
  })
})
