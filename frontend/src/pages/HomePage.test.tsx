import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { App } from '../App'
import { ADA, createAuthServer } from '../test/authServer'
import { aTweet, createTweetServer } from '../test/handlers/tweets'
import { renderSession } from '../test/renderSession'
import { server } from '../test/server'

describe('HomePage', () => {
  afterEach(() => tokenStore.set(null))

  function show(...tweets: ReturnType<typeof aTweet>[]) {
    const backend = createTweetServer(tweets)
    server.use(...backend.handlers)
    const auth = createAuthServer()
    auth.signIn(ADA)
    renderSession(<App />, { auth })
    return backend
  }

  const cards = () => screen.getAllByRole('article')

  it('shows the tweet you publish first, with no need to reload, and lets you like and delete it', async () => {
    const backend = show(aTweet({ content: 'from Bob' }))
    await screen.findByText('from Bob')

    await userEvent.type(screen.getByRole('textbox'), 'from Ada')
    await userEvent.click(screen.getByRole('button', { name: 'Publicar' }))
    await waitFor(() => expect(cards()).toHaveLength(2))
    const mine = within(cards()[0]!)
    expect(mine.getByText('from Ada')).toBeInTheDocument()

    await userEvent.click(mine.getByRole('button', { name: 'Me gusta: 0' }))
    await waitFor(() => expect(backend.state.tweets[0]).toMatchObject({ likedByMe: true, likeCount: 1 }))
    expect(mine.getByRole('button', { name: 'Me gusta: 1' })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(mine.getByRole('button', { name: 'Borrar' }))
    await userEvent.click(mine.getByRole('button', { name: 'Sí, borrar' }))
    await waitFor(() => expect(cards()).toHaveLength(1))
    expect(screen.getByText('from Bob')).toBeInTheDocument()
  })

  it('tells someone who follows nobody where to start', async () => {
    show()

    expect(await screen.findByText(/Todavía no hay tweets/)).toBeInTheDocument()
  })
})
