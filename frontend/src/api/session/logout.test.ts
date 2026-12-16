import { delay, http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ADA, BOB, BOB_PASSWORD, createAuthServer, type AuthServer } from '../../test/authServer'
import { fakeLockManager } from '../../test/fakeLockManager'
import { API } from '../../test/handlers'
import { server } from '../../test/server'
import { createApi } from '../client'
import { ApiError } from '../errors'
import { tokenStore } from '../tokenStore'
import { AuthTimeoutError } from './authTimeout'
import { wait } from './logout'
import { SessionExpiredError, type SessionListener, type SessionOptions } from './refreshCoordinator'
import { createAuthLock } from './withAuthLock'

const BOB_LOGIN = { email: 'bob@example.com', password: BOB_PASSWORD }

let auth: AuthServer
let channel: BroadcastChannel
/** What another tab hears. */
let heard: unknown[]

beforeEach(() => {
  auth = createAuthServer()
  server.use(...auth.handlers)
  heard = []
  channel = new BroadcastChannel('auth')
  channel.onmessage = (event) => heard.push(event.data)
})

afterEach(() => {
  channel.close()
  tokenStore.set(null)
})

/** One tab. The waits between retries are recorded and skipped unless a test brings its own. */
function openTab(options: SessionOptions = {}) {
  const waits: number[] = []
  const wait = async (ms: number) => void waits.push(ms)
  const { session } = createApi(API, { wait, ...options })
  const onChange = vi.fn<SessionListener>()
  session.onChange(onChange)
  return { session, changes: onChange.mock.calls, waits }
}

async function signedInTab(options?: SessionOptions) {
  auth.signIn()
  const tab = openTab(options)
  await tab.session.refreshOnce()
  tab.changes.length = 0
  return tab
}

/** Gives another call the chance to finish first, if nothing makes it wait: two whole round trips. */
async function letOthersOvertake() {
  for (let i = 0; i < 2; i++) await fetch(`${API}/users/me`)
}

describe('logout in this tab (007, Q8)', () => {
  it('signs out and tells the other tabs at once, before the server answers', async () => {
    const tab = await signedInTab()
    const release = auth.hold('logout')

    const done = tab.session.logout()

    expect(tokenStore.get()).toBeNull()
    expect(tab.changes).toEqual([[null, 'logout']])
    await release.reached
    await vi.waitFor(() => expect(heard).toEqual([{ type: 'logout' }]))
    release()
    await done
    expect(auth.jar.cookie).toBeNull()
  })

  it.each([
    ['accepted', null],
    ['rejected', 401],
  ] as const)('is not undone, nor its reason changed, by a renewal in flight that is %s', async (_case, failure) => {
    const tab = await signedInTab()
    auth.state.refreshFailure = failure
    const release = auth.hold('refresh')
    const renewal = tab.session.refreshOnce().catch((e: unknown) => e)
    await release.reached

    const done = tab.session.logout()
    release() // if accepted, it brings a new token for Ada, who has just signed out
    await Promise.all([renewal, done])

    expect(tab.changes).toEqual([[null, 'logout']])
    expect(tokenStore.get()).toBeNull()
    if (!failure) expect(auth.state.current).toBeNull() // the renewed session was closed too
  })

  it('is not undone by a renewal that was still waiting for the lock', async () => {
    const lock = createAuthLock(fakeLockManager())
    let letGo!: () => void
    const tab = await signedInTab({ lock })
    const otherTab = lock(() => new Promise<void>((resolve) => (letGo = resolve)))
    await vi.waitFor(() => expect(letGo).toBeDefined())
    const callsBefore = auth.state.calls.refresh
    const renewal = tab.session.refreshOnce().catch((e: unknown) => e)

    const done = tab.session.logout()
    letGo()
    await Promise.all([otherTab, renewal, done])

    expect(tab.changes).toEqual([[null, 'logout']])
    expect(tokenStore.get()).toBeNull()
    expect(auth.state.calls.refresh).toBe(callsBefore) // pointless by then: not even sent
  })

  it('leaves a start-up renewal it overtakes as "no session", not loading for ever', async () => {
    auth.signIn()
    const tab = openTab()
    const release = auth.hold('refresh')
    const renewal = tab.session.refreshOnce().catch(() => 'discarded')
    await release.reached

    tab.session.end('logout-elsewhere') // another tab signed out while this one was starting
    release()

    expect(await renewal).toBe('discarded')
    expect(tab.changes).toEqual([[null, null]])
    expect(tokenStore.get()).toBeNull()
  })
})

describe('logout on the server (007, Q16)', () => {
  it('asks the browser to finish the request even if the page goes away', async () => {
    const tab = await signedInTab()
    const fetched = vi.spyOn(globalThis, 'fetch') // MSW does not pass this on to its handlers

    await tab.session.logout()

    expect((fetched.mock.lastCall?.[0] as Request).keepalive).toBe(true)
    fetched.mockRestore()
  })

  it('retries twice what may be transient, with growing waits', async () => {
    const tab = await signedInTab()
    auth.failNext('logout', 503, 'network')

    await tab.session.logout()

    expect(auth.state.calls.logout).toBe(3)
    expect(auth.state.current).toBeNull()
    expect(tab.waits).toHaveLength(2)
    expect(tab.waits[0]).toBeGreaterThanOrEqual(150) // 300 ms and 600 ms, with jitter in the upper half (XIII.3)
    expect(tab.waits[0]).toBeLessThanOrEqual(300)
    expect(tab.waits[1]).toBeGreaterThanOrEqual(300)
    expect(tab.waits[1]).toBeLessThanOrEqual(600)
  })

  it('reports the failure after the third attempt; this tab stays signed out', async () => {
    const tab = await signedInTab()
    auth.failNext('logout', 503, 503, 503)

    await expect(tab.session.logout()).rejects.toMatchObject({ status: 503 })

    expect(auth.state.calls.logout).toBe(3)
    expect(tab.changes).toEqual([[null, 'logout']])
  })

  it('does not retry a 500, which a retry does not fix', async () => {
    const tab = await signedInTab()
    auth.failNext('logout', 500)

    await expect(tab.session.logout()).rejects.toBeInstanceOf(ApiError)

    expect(auth.state.calls.logout).toBe(1)
  })

  it('can be asked again after failing, with the session already closed here', async () => {
    const tab = await signedInTab()
    auth.failNext('logout', 500)
    await tab.session.logout().catch(() => undefined)

    await tab.session.logout()

    expect(auth.state.current).toBeNull()
    expect(tab.changes).toEqual([[null, 'logout']])
  })

  it('keeps its turn while it retries, so it never closes the session of who signs in next', async () => {
    let retry!: () => void
    const waiting = new Promise<void>((resolve) => (retry = resolve))
    const tab = await signedInTab({ wait: () => waiting })
    auth.failNext('logout', 503)

    const logout = tab.session.logout()
    await vi.waitFor(() => expect(auth.state.calls.logout).toBe(1))
    const login = tab.session.login(BOB_LOGIN)
    await letOthersOvertake()
    expect(auth.state.calls.login).toBe(0) // still waiting for its turn
    retry()
    await Promise.all([logout, login])

    expect(tab.changes).toEqual([
      [null, 'logout'],
      [BOB, null],
    ])
    expect(auth.jar.cookie).not.toBeNull()
    expect(auth.jar.cookie).toBe(auth.state.current)
  })

  it('tells the other tabs again when the server is done, for one that was starting meanwhile', async () => {
    const tab = await signedInTab()

    await tab.session.logout()

    await vi.waitFor(() => expect(heard).toEqual([{ type: 'logout' }, { type: 'logout' }]))
  })

  it('gives up in time if the server never answers, and lets the next one in', async () => {
    const tab = await signedInTab({ timeoutMs: 100 })
    server.use(
      http.post(`${API}/auth/logout`, async () => {
        await delay('infinite')
        return new HttpResponse(null, { status: 204 })
      }),
    )

    await expect(tab.session.logout()).rejects.toBeInstanceOf(AuthTimeoutError)

    await tab.session.login(BOB_LOGIN)
    expect(tab.changes.at(-1)).toEqual([BOB, null])
  })

  it('counts the waits between retries in that time, with the real clock', async () => {
    auth.signIn(ADA)
    const { session } = createApi(API, { timeoutMs: 60 }) // less than the first wait, 150 ms at least
    auth.failNext('logout', 503, 503, 503)

    await expect(session.logout()).rejects.toBeInstanceOf(AuthTimeoutError)

    expect(auth.state.calls.logout).toBe(1)
  })
})

describe('a logout whose page was left before its request went out (007, Q16)', () => {
  /** Signed in, then signed out on a page that goes away while the logout waits for its turn. */
  async function interruptedLogout() {
    let gone = false
    const tab = await signedInTab({ lock: (fn) => (gone ? new Promise(() => undefined) : fn()) })
    gone = true
    void tab.session.logout()
    expect(auth.state.calls.logout).toBe(0)
  }

  it('is finished by the next page, which does not open the session again', async () => {
    await interruptedLogout()
    const renewals = auth.state.calls.refresh
    const next = openTab()

    await expect(next.session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    expect(next.changes).toEqual([[null, null]])
    expect(auth.state.calls.refresh).toBe(renewals)
    expect(auth.state.current).toBeNull()
    expect(auth.jar.cookie).toBeNull()
  })

  it('stays pending while the server cannot be told, and the session stays closed', async () => {
    await interruptedLogout()
    auth.failNext('logout', 500)
    await expect(openTab().session.refreshOnce()).rejects.toBeInstanceOf(ApiError)
    expect(tokenStore.get()).toBeNull()
    expect(auth.state.current).not.toBeNull()

    await expect(openTab().session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    expect(auth.state.current).toBeNull()
  })

  const EVE = { email: 'eve@example.com', username: 'eve', displayName: 'Eve', password: 'correct horse' }
  it.each([
    ['signs in', 'bob', (tab: ReturnType<typeof openTab>) => tab.session.login(BOB_LOGIN)],
    ['registers', 'eve', (tab: ReturnType<typeof openTab>) => tab.session.register(EVE)],
  ])('is over once someone %s: it never closes their session', async (_case, username, open) => {
    await interruptedLogout()
    await open(openTab())

    const reloaded = openTab()
    await reloaded.session.refreshOnce()

    expect(reloaded.changes).toEqual([[expect.objectContaining({ username }), null]])
    expect(auth.state.calls.logout).toBe(0)
  })

  it('is still pending after a rejected sign-in', async () => {
    await interruptedLogout()
    await expect(openTab().session.login({ ...BOB_LOGIN, password: 'nope' })).rejects.toMatchObject({ status: 401 })

    await expect(openTab().session.refreshOnce()).rejects.toBeInstanceOf(SessionExpiredError)

    expect(auth.state.current).toBeNull()
  })

  it('is not left pending by a logout that reached the server', async () => {
    const tab = await signedInTab()
    await tab.session.logout()
    auth.signIn(BOB)

    const reloaded = openTab()
    await reloaded.session.refreshOnce()

    expect(reloaded.changes).toEqual([[BOB, null]])
  })

  it('works as before where the browser does not let us store anything', async () => {
    const blocked = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new DOMException('blocked', 'SecurityError')
    })
    const tab = await signedInTab()

    await tab.session.logout()

    expect(auth.state.current).toBeNull()
    blocked.mockRestore()
  })
})

describe('wait', () => {
  it('ends as soon as the signal aborts, or at once if it already had', async () => {
    await expect(wait(60_000, AbortSignal.timeout(10))).rejects.toBeDefined()
    await expect(wait(60_000, AbortSignal.abort(new Error('too late')))).rejects.toThrow('too late')
  })

  it('resolves when the time passes', async () => {
    await expect(wait(1, new AbortController().signal)).resolves.toBeUndefined()
  })
})
