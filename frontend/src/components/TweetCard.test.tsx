import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import type { Tweet } from '../api/types'
import { useTimeline } from '../api/tweets'
import { SessionGate } from '../auth/SessionGate'
import { ADA, BOB, createAuthServer } from '../test/authServer'
import { aTweet, createTweetServer } from '../test/handlers/tweets'
import { renderSession } from '../test/renderSession'
import { server } from '../test/server'
import { TweetCard } from './TweetCard'

/** The cards as a list shows them: what they change comes back through the cache. */
function Cards() {
  return useTimeline().data?.map((tweet) => <TweetCard key={tweet.id} tweet={tweet} />)
}

describe('TweetCard', () => {
  afterEach(() => tokenStore.set(null))

  async function show(tweet: Tweet, { signedIn = true } = {}) {
    const backend = createTweetServer([tweet])
    server.use(...backend.handlers)
    const auth = createAuthServer()
    if (signedIn) auth.signIn(ADA)
    renderSession(
      <SessionGate>
        <Cards />
      </SessionGate>,
      { auth, route: '/u/bob' },
    )
    await screen.findByRole('article')
    return backend
  }

  const like = () => screen.getByRole('button', { name: /^Me gusta/ })

  it('shows who wrote it, what and when', async () => {
    await show(aTweet({ author: BOB, content: 'first\nsecond', createdAt: '2025-03-02T12:00:00Z' }))

    const card = within(screen.getByRole('article'))
    expect(card.getByRole('link', { name: /Bob Kahn.*@bob/ })).toHaveAttribute('href', '/u/bob')
    expect(card.getByText(/first\s+second/)).toBeInTheDocument()
    expect(card.getByText('2 mar 2025')).toHaveAttribute('datetime', '2025-03-02T12:00:00Z')
  })

  describe('like', () => {
    it('likes at once, without waiting for the server, and takes it back', async () => {
      const tweet = aTweet({ likeCount: 2 })
      const backend = await show(tweet)
      const release = backend.hold('like')
      expect(like()).toHaveAttribute('aria-pressed', 'false')

      await userEvent.click(like())
      expect(like()).toHaveAttribute('aria-pressed', 'true')
      expect(like()).toHaveTextContent('3')
      expect(backend.state.tweets[0]).toMatchObject({ likedByMe: true, likeCount: 3 })
      release()
      await waitFor(() => expect(like()).not.toHaveAttribute('aria-busy', 'true'))
      expect(like()).toHaveTextContent('3')

      await userEvent.click(like())
      await waitFor(() => expect(backend.callsTo('unlike')).toEqual([tweet.id]))
      expect(like()).toHaveAttribute('aria-pressed', 'false')
      expect(like()).toHaveTextContent('2')
    })

    it('goes back to how it was, and says so, when the server fails', async () => {
      const backend = await show(aTweet({ likeCount: 2 }))
      backend.failNext('like', 500)

      await userEvent.click(like())

      expect(await screen.findByRole('alert')).toHaveTextContent('req-like')
      expect(like()).toHaveAttribute('aria-pressed', 'false')
      expect(like()).toHaveTextContent('2')
    })

    it('sends a visitor to sign in, to come back here', async () => {
      await show(aTweet({ likeCount: 2 }), { signedIn: false })

      expect(screen.getByRole('link', { name: /2.*Iniciá sesión/ })).toHaveAttribute('href', '/login?next=%2Fu%2Fbob')
      expect(screen.queryByRole('button')).not.toBeInTheDocument()
    })
  })

  describe('delete', () => {
    const remove = () => screen.getByRole('button', { name: 'Borrar' })

    it('is only for your own tweets', async () => {
      await show(aTweet({ author: BOB }))

      expect(screen.queryByRole('button', { name: 'Borrar' })).not.toBeInTheDocument()
    })

    it('deletes it once confirmed', async () => {
      const tweet = aTweet({ author: ADA })
      const backend = await show(tweet)

      await userEvent.click(remove())
      expect(backend.callsTo('delete')).toEqual([])
      await userEvent.click(screen.getByRole('button', { name: 'Sí, borrar' }))

      await waitFor(() => expect(screen.queryByRole('article')).not.toBeInTheDocument())
      expect(backend.state.tweets).toEqual([])
    })

    it('keeps it when the user changes their mind', async () => {
      const backend = await show(aTweet({ author: ADA }))

      await userEvent.click(remove())
      expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus()
      await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

      expect(remove()).toHaveFocus()
      expect(backend.callsTo('delete')).toEqual([])
    })

    it('keeps it, and says so, when the server fails', async () => {
      const backend = await show(aTweet({ author: ADA }))
      backend.failNext('delete', 500)

      await userEvent.click(remove())
      await userEvent.click(screen.getByRole('button', { name: 'Sí, borrar' }))

      expect(await screen.findByRole('alert')).toHaveTextContent('req-delete')
      expect(screen.getByRole('article')).toBeInTheDocument()
    })
  })
})
