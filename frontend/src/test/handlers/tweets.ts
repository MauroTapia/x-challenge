import { http, HttpResponse, type HttpHandler } from 'msw'
import type { CreateTweetRequest, Tweet, TweetPage, UserSummary } from '../../api/types'
import { ADA, BOB, problem } from '../authServer'
import { API } from '../handlers'

let lastId = 0

export const aTweet = (overrides: Partial<Tweet> = {}): Tweet => ({
  id: `10000000-0000-0000-0000-${String(++lastId).padStart(12, '0')}`,
  author: BOB,
  content: 'Hello from Bob',
  createdAt: '2026-12-16T12:00:00Z',
  likeCount: 0,
  likedByMe: false,
  ...overrides,
})

type Operation = 'list' | 'create' | 'like' | 'unlike' | 'delete'

/** In-memory stand-in for the tweets, likes and timeline backend, as seen by `viewer`. Newest first. */
export function createTweetServer(initial: Tweet[] = [], { viewer = ADA as UserSummary, pageSize = 20 } = {}) {
  const state = {
    tweets: [...initial],
    calls: [] as { operation: Operation; detail: string | null }[],
  }
  const failures: Partial<Record<Operation, number>> = {}
  const gates: Partial<Record<Operation, Promise<void>>> = {}

  /** The next call to `operation` is rejected with this status. */
  const failNext = (operation: Operation, status: number) => void (failures[operation] = status)

  /** Holds the next answer to `operation`, already decided by the server, until the result is called. */
  function hold(operation: Operation) {
    let open!: () => void
    gates[operation] = new Promise<void>((resolve) => (open = resolve))
    return () => open()
  }

  async function answer(operation: Operation, detail: string | null, decide: () => Response) {
    state.calls.push({ operation, detail })
    const status = failures[operation]
    delete failures[operation]
    const response = status
      ? HttpResponse.json(problem(status, `Status ${status}`, `req-${operation}`), { status })
      : decide()
    const gate = gates[operation]
    delete gates[operation]
    await gate
    return response
  }

  const notFound = () => HttpResponse.json(problem(404, 'Not Found'), { status: 404 })

  function page(request: Request, tweets: Tweet[]) {
    const cursor = new URL(request.url).searchParams.get('cursor')
    return answer('list', cursor, () => {
      const start = cursor ? tweets.findIndex((tweet) => `after-${tweet.id}` === cursor) + 1 : 0
      const items = tweets.slice(start, start + pageSize)
      const more = start + pageSize < tweets.length
      const body: TweetPage = { items, nextCursor: more ? `after-${items.at(-1)!.id}` : null }
      return HttpResponse.json(body)
    })
  }

  const setLiked = (operation: 'like' | 'unlike', id: string) =>
    answer(operation, id, () => {
      const tweet = state.tweets.find((each) => each.id === id)
      if (!tweet) return notFound()
      const likedByMe = operation === 'like'
      const likeCount = tweet.likeCount + Number(likedByMe) - Number(tweet.likedByMe)
      state.tweets = state.tweets.map((each) => (each.id === id ? { ...each, likedByMe, likeCount } : each))
      return new HttpResponse(null, { status: 204 })
    })

  const handlers: HttpHandler[] = [
    http.get(`${API}/timeline`, ({ request }) => page(request, state.tweets)),
    http.get<{ username: string }>(`${API}/users/:username/tweets`, ({ request, params }) =>
      page(
        request,
        state.tweets.filter((tweet) => tweet.author.username === params.username),
      ),
    ),
    http.post<never, CreateTweetRequest>(`${API}/tweets`, async ({ request }) => {
      const content = (await request.json()).content.trim()
      return answer('create', content, () => {
        const length = [...content].length
        if (length < 1 || length > 280) return HttpResponse.json(problem(400, 'Bad Request'), { status: 400 })
        const tweet = aTweet({ author: viewer, content, createdAt: new Date().toISOString() })
        state.tweets = [tweet, ...state.tweets]
        return HttpResponse.json(tweet, { status: 201 })
      })
    }),
    http.delete<{ id: string }>(`${API}/tweets/:id`, ({ params }) =>
      answer('delete', params.id, () => {
        const tweet = state.tweets.find((each) => each.id === params.id)
        if (!tweet) return notFound()
        if (tweet.author.id !== viewer.id) return HttpResponse.json(problem(403, 'Forbidden'), { status: 403 })
        state.tweets = state.tweets.filter((each) => each.id !== params.id)
        return new HttpResponse(null, { status: 204 })
      }),
    ),
    http.post<{ id: string }>(`${API}/tweets/:id/like`, ({ params }) => setLiked('like', params.id)),
    http.delete<{ id: string }>(`${API}/tweets/:id/like`, ({ params }) => setLiked('unlike', params.id)),
  ]

  const callsTo = (operation: Operation) =>
    state.calls.filter((call) => call.operation === operation).map((call) => call.detail)

  return { state, handlers, failNext, hold, callsTo }
}
