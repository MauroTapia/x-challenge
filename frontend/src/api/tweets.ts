import {
  useInfiniteQuery,
  useMutation,
  useQueryClient,
  type InfiniteData,
  type QueryClient,
} from '@tanstack/react-query'
import { api } from './client'
import { ApiError } from './errors'
import { idempotentMutationRetry } from './retry'
import type { Tweet, TweetPage } from './types'

type TweetPages = InfiniteData<TweetPage, string | null>

/** Every list of tweets hangs from `all`, so a change to a tweet reaches all of them. No user id in the keys (007). */
const tweetKeys = {
  all: ['tweets'] as const,
  timeline: ['tweets', 'timeline'] as const,
  byUser: (username: string) => ['tweets', 'user', username.toLowerCase()] as const,
}

/** The body of a 2xx answer, or the ApiError that screens and retries understand. */
function bodyOf<T>({ data, error, response }: { data?: T; error?: unknown; response: Response }): T {
  if (!response.ok) throw new ApiError(response.status, error)
  return data as T
}

const pagination = {
  initialPageParam: null as string | null,
  getNextPageParam: (page: TweetPage) => page.nextCursor,
  select: (data: TweetPages) => data.pages.flatMap((page) => page.items),
}

/** Home timeline: the people you follow and you, newest first. */
export function useTimeline() {
  return useInfiniteQuery({
    ...pagination,
    queryKey: tweetKeys.timeline,
    queryFn: async ({ pageParam, signal }) =>
      bodyOf(await api.GET('/timeline', { params: { query: { cursor: pageParam ?? undefined } }, signal })),
  })
}

/** The tweets of one user, newest first. */
export function useUserTweets(username: string) {
  return useInfiniteQuery({
    ...pagination,
    queryKey: tweetKeys.byUser(username),
    queryFn: async ({ pageParam, signal }) =>
      bodyOf(
        await api.GET('/users/{username}/tweets', {
          params: { path: { username }, query: { cursor: pageParam ?? undefined } },
          signal,
        }),
      ),
  })
}

/** What <TweetList> shows. */
export type TweetFeed = ReturnType<typeof useTimeline>

/**
 * Changes the lists already loaded, instead of loading every page again. A request in flight was answered, or will be
 * put together, from what there was before the change, and would undo it: it is cancelled first. A list that had nothing
 * to show yet starts again; a next page is asked for again by whoever shows the list.
 */
async function changeLists(
  queryClient: QueryClient,
  change: (data: TweetPages) => TweetPages,
  queryKey: readonly string[] = tweetKeys.all,
) {
  await queryClient.cancelQueries({ queryKey })
  queryClient.setQueriesData<TweetPages>({ queryKey }, (data) => data && change(data))
  void queryClient.invalidateQueries({ queryKey, predicate: (query) => query.state.data === undefined })
}

const changeItems =
  (change: (items: Tweet[]) => Tweet[]) =>
  (data: TweetPages): TweetPages => ({
    ...data,
    pages: data.pages.map((page) => ({ ...page, items: change(page.items) })),
  })

const prepend =
  (tweet: Tweet) =>
  (data: TweetPages): TweetPages => {
    const known = data.pages.some((page) => page.items.some(({ id }) => id === tweet.id))
    if (known) return data
    return {
      ...data,
      pages: data.pages.map((page, index) => (index === 0 ? { ...page, items: [tweet, ...page.items] } : page)),
    }
  }

/** Never retried: POST /tweets is not idempotent (XIII.1). */
export function useCreateTweet() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (content: string) => bodyOf(await api.POST('/tweets', { body: { content } })),
    onSuccess: async (tweet) => {
      await Promise.all([
        changeLists(queryClient, prepend(tweet), tweetKeys.timeline),
        changeLists(queryClient, prepend(tweet), tweetKeys.byUser(tweet.author.username)),
      ])
    },
  })
}

/** The tweet as it is once the viewer likes it, or stops liking it. */
export function withLike(tweet: Tweet, liked: boolean): Tweet {
  if (tweet.likedByMe === liked) return tweet
  return { ...tweet, likedByMe: liked, likeCount: Math.max(0, tweet.likeCount + (liked ? 1 : -1)) }
}

export function useLikeTweet() {
  const queryClient = useQueryClient()
  return useMutation({
    ...idempotentMutationRetry,
    mutationFn: async ({ id, liked }: { id: string; liked: boolean }) => {
      const params = { path: { id } }
      bodyOf(
        liked ? await api.POST('/tweets/{id}/like', { params }) : await api.DELETE('/tweets/{id}/like', { params }),
      )
    },
    onSuccess: (_, { id, liked }) =>
      changeLists(
        queryClient,
        changeItems((items) => items.map((tweet) => (tweet.id === id ? withLike(tweet, liked) : tweet))),
      ),
  })
}

export function useDeleteTweet() {
  const queryClient = useQueryClient()
  return useMutation({
    ...idempotentMutationRetry,
    mutationFn: async (id: string) => {
      const result = await api.DELETE('/tweets/{id}', { params: { path: { id } } })
      if (result.response.status !== 404) bodyOf(result) // 404: deleted somewhere else, which is what was wanted
    },
    onSuccess: (_, id) =>
      changeLists(
        queryClient,
        changeItems((items) => items.filter((tweet) => tweet.id !== id)),
      ),
  })
}
