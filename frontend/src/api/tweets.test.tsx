import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import { ADA } from '../test/authServer'
import { aTweet, createTweetServer } from '../test/handlers/tweets'
import { server } from '../test/server'
import { useCreateTweet, useDeleteTweet, useLikeTweet, useTimeline, useUserTweets } from './tweets'

describe('tweet hooks', () => {
  function setup(...[tweets, options]: Parameters<typeof createTweetServer>) {
    const backend = createTweetServer(tweets, options)
    server.use(...backend.handlers)
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30_000 } } })
    const wrapper = ({ children }: { children: ReactNode }) => (
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    )
    const { result } = renderHook(
      () => ({
        timeline: useTimeline(),
        mine: useUserTweets('ada'),
        create: useCreateTweet(),
        like: useLikeTweet(),
        remove: useDeleteTweet(),
      }),
      { wrapper },
    )
    const contents = () => result.current.timeline.data?.map((tweet) => tweet.content)
    const loaded = () =>
      waitFor(() => expect(result.current.timeline.isSuccess && result.current.mine.isSuccess).toBe(true))
    return { backend, result, contents, loaded }
  }

  const three = () => ['one', 'two', 'three'].map((content) => aTweet({ content, author: ADA }))

  it('follows nextCursor to the last page', async () => {
    const { result, contents, loaded } = setup(three(), { pageSize: 2 })
    await loaded()
    expect(contents()).toEqual(['one', 'two'])
    expect(result.current.timeline.hasNextPage).toBe(true)

    await act(() => result.current.timeline.fetchNextPage())

    await waitFor(() => expect(contents()).toEqual(['one', 'two', 'three']))
    expect(result.current.timeline.hasNextPage).toBe(false)
  })

  it('puts a new tweet first in the timeline and in its author’s list, without loading them again', async () => {
    const { backend, result, contents, loaded } = setup(three())
    await loaded()

    await act(() => result.current.create.mutateAsync('new'))

    await waitFor(() => expect(contents()).toEqual(['new', 'one', 'two', 'three']))
    expect(result.current.mine.data?.[0]?.content).toBe('new')
    expect(backend.callsTo('list')).toHaveLength(2)
  })

  it('updates a like in every list that shows the tweet', async () => {
    const tweets = three()
    const { result, loaded } = setup(tweets)
    await loaded()

    await act(() => result.current.like.mutateAsync({ id: tweets[1]!.id, liked: true }))

    await waitFor(() => expect(result.current.timeline.data?.[1]).toMatchObject({ likedByMe: true, likeCount: 1 }))
    expect(result.current.mine.data?.[1]).toMatchObject({ likedByMe: true, likeCount: 1 })
  })

  it('does not bring back a deleted tweet when a page was loading meanwhile', async () => {
    const tweets = three()
    const { backend, result, contents, loaded } = setup(tweets, { pageSize: 2 })
    await loaded()
    const releasePage = backend.hold('list')
    act(() => void result.current.timeline.fetchNextPage())
    await waitFor(() => expect(backend.callsTo('list')).toHaveLength(3))

    await act(() => result.current.remove.mutateAsync(tweets[0]!.id))
    releasePage()
    await waitFor(() => expect(contents()).toEqual(['two']))
    await act(() => result.current.timeline.fetchNextPage())

    await waitFor(() => expect(contents()).toEqual(['two', 'three']))
  })

  it('shows a tweet created while the first page was loading', async () => {
    const { backend, result, contents } = setup(three())
    const releasePage = backend.hold('list')
    await waitFor(() => expect(backend.callsTo('list')).toHaveLength(2))

    await act(() => result.current.create.mutateAsync('new'))
    releasePage()

    await waitFor(() => expect(contents()).toEqual(['new', 'one', 'two', 'three']))
  })

  it('takes a tweet that no longer exists as deleted', async () => {
    const tweets = three()
    const { backend, result, contents, loaded } = setup(tweets)
    await loaded()
    backend.failNext('delete', 404)

    await act(() => result.current.remove.mutateAsync(tweets[0]!.id))

    await waitFor(() => expect(contents()).toEqual(['two', 'three']))
  })

  it('keeps the tweet when the server refuses to delete it', async () => {
    const tweets = three()
    const { backend, result, contents, loaded } = setup(tweets)
    await loaded()
    backend.failNext('delete', 403)

    await act(async () => {
      await expect(result.current.remove.mutateAsync(tweets[0]!.id)).rejects.toMatchObject({ status: 403 })
    })

    expect(contents()).toEqual(['one', 'two', 'three'])
  })
})
