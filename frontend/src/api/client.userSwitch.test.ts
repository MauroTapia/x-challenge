import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ADA, ADA_PASSWORD, BOB, BOB_PASSWORD, createAuthServer, problem, type AuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { server } from '../test/server'
import { createApi, type Api } from './client'
import type { SessionListener } from './session/refreshCoordinator'
import { tokenStore } from './tokenStore'

const ADA_LOGIN = { email: 'ada@example.com', password: ADA_PASSWORD }
const BOB_LOGIN = { email: 'bob@example.com', password: BOB_PASSWORD }

/**
 * A request belongs to whoever made it (007, H1). The interceptor sends it again after a 401, with the token of that
 * moment; if another user has signed in meanwhile, that would be acting in their name.
 */
describe('a request never changes hands', () => {
  let auth: AuthServer
  let api: Api
  let changes: Parameters<SessionListener>[]
  /** Every POST /tweets the server got: whose token it carried, and what it said. */
  let tweets: { as: string; content: string }[]

  beforeEach(() => {
    auth = createAuthServer()
    api = createApi(API)
    changes = []
    tweets = []
    const owners = new Map<string, string>()
    api.session.onChange((user, reason) => {
      changes.push([user, reason])
      if (user) owners.set(`Bearer ${tokenStore.get()}`, user.username)
    })
    server.use(
      ...auth.handlers,
      http.post<never, { content: string }>(`${API}/tweets`, async ({ request }) => {
        const bearer = request.headers.get('Authorization') ?? ''
        const { content } = await request.json()
        tweets.push({ as: owners.get(bearer) ?? 'nobody', content })
        await answer.held
        return auth.state.validAccess.has(bearer.replace('Bearer ', ''))
          ? HttpResponse.json({}, { status: 201 })
          : HttpResponse.json(problem(401, 'Unauthorized', 'req-401-tweet'), { status: 401 })
      }),
    )
  })

  afterEach(() => {
    tokenStore.set(null)
    answer.held = undefined
  })

  /** Set `held` to keep the answers to POST /tweets on their way. */
  const answer: { held?: Promise<void> } = {}
  function holdTweetAnswers() {
    let release!: () => void
    answer.held = new Promise<void>((resolve) => (release = resolve))
    return () => {
      answer.held = undefined
      release()
    }
  }

  const tweet = (content: string) => api.client.POST('/tweets', { body: { content } })

  it("does not send Ada's tweet as Bob when Bob signs in before her 401 arrives", async () => {
    await api.session.login(ADA_LOGIN)
    auth.expireAccessTokens()
    const release = holdTweetAnswers()
    const adasTweet = tweet('soy ada')
    await vi.waitFor(() => expect(tweets).toHaveLength(1))

    api.session.end('logout')
    await api.session.login(BOB_LOGIN)
    release()
    const { response, error } = await adasTweet

    expect(tweets).toEqual([{ as: 'ada', content: 'soy ada' }]) // sent once, and never as bob
    expect(response.status).toBe(401)
    expect(error?.requestId).toBe('req-401-tweet')
    expect(changes.at(-1)).toEqual([BOB, null]) // Bob's session is untouched
  })

  it("does not send Ada's tweet as Bob when renewing her session returns Bob's, opened in another tab", async () => {
    await api.session.login(ADA_LOGIN)
    auth.expireAccessTokens()
    auth.signIn(BOB) // tabs share the cookie, and a login is not broadcast (001, Q18)

    const { response } = await tweet('soy ada')

    expect(tweets).toEqual([{ as: 'ada', content: 'soy ada' }])
    expect(response.status).toBe(401)
    expect(changes.at(-1)).toEqual([BOB, null]) // this tab is Bob's now, and knows it
  })

  it('still sends it again for the same user, with the new token', async () => {
    await api.session.login(ADA_LOGIN)
    auth.expireAccessTokens()

    const { response } = await tweet('soy ada')

    expect(response.status).toBe(201)
    expect(tweets).toEqual([
      { as: 'ada', content: 'soy ada' },
      { as: 'ada', content: 'soy ada' },
    ])
    expect(changes).toEqual([
      [ADA, null],
      [ADA, null],
    ])
  })

  it("does not end Bob's session when a request of Ada's, sent again, is rejected late", async () => {
    await api.session.login(ADA_LOGIN)
    auth.expireAccessTokens()
    // as soon as her session is renewed, the new token stops working too and its answer is kept on its way
    const sentAgain = new Promise<{ release: () => void }>((resolve) => {
      const stop = api.session.onChange(() => {
        stop()
        auth.expireAccessTokens()
        resolve({ release: holdTweetAnswers() })
      })
    })
    const adasTweet = tweet('soy ada') // 401, renewed, and sent again with a token that is rejected too
    const { release } = await sentAgain
    await vi.waitFor(() => expect(tweets).toHaveLength(2))

    api.session.end('logout')
    await api.session.login(BOB_LOGIN)
    release()
    const { response } = await adasTweet

    expect(response.status).toBe(401)
    expect(changes.at(-1)).toEqual([BOB, null])
    expect(tokenStore.get()).not.toBeNull()
  })
})
