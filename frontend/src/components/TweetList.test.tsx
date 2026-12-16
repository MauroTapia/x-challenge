import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { useUserTweets } from '../api/tweets'
import { tokenStore } from '../api/tokenStore'
import { SessionGate } from '../auth/SessionGate'
import { BOB } from '../test/authServer'
import { aTweet, createTweetServer } from '../test/handlers/tweets'
import { renderSession } from '../test/renderSession'
import { server } from '../test/server'
import { TweetList } from './TweetList'

function BobsTweets() {
  return <TweetList feed={useUserTweets('bob')} emptyMessage="Todavía no hay tweets." />
}

describe('TweetList', () => {
  afterEach(() => {
    tokenStore.set(null)
    vi.unstubAllGlobals()
  })

  function show(count: number, prepare: (backend: ReturnType<typeof createTweetServer>) => void = () => undefined) {
    const tweets = Array.from({ length: count }, (_, i) => aTweet({ author: BOB, content: `tweet ${i + 1}` }))
    const backend = createTweetServer(tweets, { pageSize: 2 })
    prepare(backend)
    server.use(...backend.handlers)
    renderSession(
      <SessionGate>
        <BobsTweets />
      </SessionGate>,
    )
    return backend
  }

  const shown = () => screen.queryAllByRole('article').map((card) => within(card).getByText(/^tweet/).textContent)

  /** jsdom computes no layout: the test says when the end of the list comes near. */
  function stubIntersectionObserver() {
    const active = new Set<() => void>()
    vi.stubGlobal(
      'IntersectionObserver',
      class {
        private readonly notify: () => void
        constructor(callback: (entries: { isIntersecting: boolean }[]) => void) {
          this.notify = () => callback([{ isIntersecting: true }])
        }
        observe() {
          active.add(this.notify)
        }
        disconnect() {
          active.delete(this.notify)
        }
      },
    )
    return { active, reachEnd: () => act(async () => active.forEach((notify) => notify())) }
  }

  it('loads the next page when the end comes near, until the last one', async () => {
    const { active, reachEnd } = stubIntersectionObserver()
    const backend = show(5)
    await waitFor(() => expect(shown()).toEqual(['tweet 1', 'tweet 2']))

    await reachEnd()
    await waitFor(() => expect(shown()).toHaveLength(4))
    await waitFor(() => expect(active.size).toBe(1))
    await reachEnd()

    await waitFor(() => expect(shown()).toEqual(['tweet 1', 'tweet 2', 'tweet 3', 'tweet 4', 'tweet 5']))
    expect(active.size).toBe(0)
    expect(backend.callsTo('list')).toHaveLength(3)
    expect(screen.queryByRole('button', { name: 'Cargar más' })).not.toBeInTheDocument()
  })

  it('can be asked for more without scrolling', async () => {
    show(3)

    await userEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))

    await waitFor(() => expect(shown()).toHaveLength(3))
  })

  it('keeps what it has when the next page fails, and waits to be told to try again', async () => {
    const { active } = stubIntersectionObserver()
    const backend = show(3)
    await waitFor(() => expect(shown()).toHaveLength(2))
    backend.failNext('list', 500)

    await userEvent.click(screen.getByRole('button', { name: 'Cargar más' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('req-list')
    expect(shown()).toHaveLength(2)
    expect(active.size).toBe(0)
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    await waitFor(() => expect(shown()).toHaveLength(3))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says why there is nothing when the first page fails, and tries again', async () => {
    show(1, (backend) => backend.failNext('list', 500))

    expect(await screen.findByRole('alert')).toHaveTextContent('req-list')
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))

    await waitFor(() => expect(shown()).toEqual(['tweet 1']))
  })

  it('says so when there are no tweets', async () => {
    show(0)

    expect(await screen.findByText('Todavía no hay tweets.')).toBeInTheDocument()
  })
})
