import { beforeEach, describe, expect, it } from 'vitest'
import { createApiClient } from '../api/client'
import { ADA, ADA_PASSWORD, BOB, createAuthServer, problem, type AuthServer } from './authServer'
import { API } from './handlers'
import { server } from './server'

// The fake backend decides what the session tests can prove, so its own rules are tested.
describe('fake auth server', () => {
  let auth: AuthServer
  const client = createApiClient(API)

  beforeEach(() => {
    auth = createAuthServer()
    server.use(...auth.handlers)
  })

  it('signs in with the right password, whatever the case of the email, and rejects the rest alike', async () => {
    const ok = await client.POST('/auth/login', { body: { email: ' ADA@example.com ', password: ADA_PASSWORD } })
    const wrong = await client.POST('/auth/login', { body: { email: 'ada@example.com', password: 'nope' } })
    const unknown = await client.POST('/auth/login', { body: { email: 'x@example.com', password: 'nope' } })

    expect(ok.data?.user).toEqual(ADA)
    expect([wrong.response.status, unknown.response.status]).toEqual([401, 401])
    expect(auth.jar.cookie).toBe(auth.state.current)
  })

  it('registers an account, then reports every field that clashes', async () => {
    const body = { email: 'eve@example.com', username: 'eve', displayName: 'Eve', password: 'correct horse' }

    const created = await client.POST('/auth/register', { body })
    const clash = await client.POST('/auth/register', { body: { ...body, username: 'EVE' } })

    expect(created.response.status).toBe(201)
    expect(created.data?.user.username).toBe('eve')
    expect(clash.response.status).toBe(409)
    expect(clash.error?.errors?.map((e) => e.field)).toEqual(['email', 'username'])
  })

  it('keeps the user of the session when it is renewed', async () => {
    auth.signIn(BOB)

    const { data } = await client.POST('/auth/refresh')

    expect(data?.user).toEqual(BOB)
  })

  it('ends the session on logout, and clears the cookie on it and on every rejected renewal', async () => {
    auth.signIn()
    const revoked = auth.jar.cookie

    expect((await client.POST('/auth/logout')).response.status).toBe(204)
    expect(auth.jar.cookie).toBeNull()
    auth.jar.cookie = revoked
    expect((await client.POST('/auth/refresh')).response.status).toBe(401)
    expect(auth.jar.cookie).toBeNull()
  })

  it('answers with the queued failures first, in order', async () => {
    auth.signIn()
    auth.failNext('logout', 'network', 503, problem(400, 'Bad Request'))

    await expect(client.POST('/auth/logout')).rejects.toBeInstanceOf(TypeError)
    const statuses = [
      await client.POST('/auth/logout'),
      await client.POST('/auth/logout'),
      await client.POST('/auth/logout'),
    ]

    expect(statuses.map((r) => r.response.status)).toEqual([503, 400, 204])
    expect(auth.state.calls.logout).toBe(4)
  })

  it('applies the cookie of a held answer when it arrives, not when it was decided', async () => {
    const release = auth.hold('refresh')
    const renewal = client.POST('/auth/refresh') // no cookie: decided as a 401
    await release.reached

    await client.POST('/auth/login', { body: { email: 'ada@example.com', password: ADA_PASSWORD } })
    expect(auth.jar.cookie).not.toBeNull()
    release()
    await renewal

    expect(auth.jar.cookie).toBeNull() // what a browser does: the late 401 deletes the new cookie
  })
})
