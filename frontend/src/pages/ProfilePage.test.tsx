import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { SessionGate } from '../auth/SessionGate'
import { ADA, BOB, createAuthServer } from '../test/authServer'
import { aTweet, createTweetServer } from '../test/handlers/tweets'
import { renderSession } from '../test/renderSession'
import { server } from '../test/server'
import { createUsersServer } from '../test/usersServer'
import { HomePage } from './HomePage'
import { ProfilePage } from './ProfilePage'

describe('ProfilePage', () => {
  afterEach(() => tokenStore.set(null))

  function setup({ route = '/u/bob', signedIn = true, pageSize = 20 } = {}) {
    const auth = createAuthServer()
    if (signedIn) auth.signIn()
    const users = createUsersServer(auth, { pageSize })
    users.add({ ...BOB, bio: 'Protocolos y café', tweetsCount: 7 })
    users.add({ username: 'cleo', displayName: 'Cleo Paz' })
    const page = (
      <SessionGate>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/u/:username" element={<ProfilePage />} />
        </Routes>
      </SessionGate>
    )
    return { auth, users, open: () => renderSession(page, { route, auth, users }) }
  }

  const button = (name: string) => screen.findByRole('button', { name })
  const counters = async () => (await screen.findByRole('list', { name: 'Contadores' })).textContent
  const tab = (name: string) => screen.findByRole('link', { name })
  const people = async (name: string) =>
    within(await screen.findByRole('list', { name }))
      .getAllByRole('listitem')
      .map((item) => within(item).getAllByRole('link')[0]!.getAttribute('href'))

  it('shows who it is, the bio and the counters', async () => {
    const { users, open } = setup()
    users.follow('cleo', 'bob')
    open()

    expect(await screen.findByRole('heading', { name: 'Bob Kahn' })).toBeInTheDocument()
    expect(screen.getByText('@bob')).toBeInTheDocument()
    expect(screen.getByText('Protocolos y café')).toBeInTheDocument()
    expect(await counters()).toBe('7 tweets1 seguidor0 seguidos')
    expect(document.title).toBe('@bob · x-challenge')
  })

  it('follows and unfollows, and the counter moves with it', async () => {
    const { users, open } = setup()
    open()

    await userEvent.click(await button('Seguir a @bob'))
    await button('Dejar de seguir a @bob')
    expect(await counters()).toContain('1 seguidor')
    expect(users.calls).toContain('POST /users/bob/follow')

    await userEvent.click(await button('Dejar de seguir a @bob'))
    await button('Seguir a @bob')
    expect(await counters()).toContain('0 seguidores')
  })

  it('shows you among the followers as soon as you follow', async () => {
    setup({ route: '/u/bob?tab=followers' }).open()
    expect(await screen.findByText('@bob todavía no tiene seguidores.')).toBeInTheDocument()

    await userEvent.click(await button('Seguir a @bob'))

    expect(await people('Seguidores')).toEqual(['/u/ada'])
  })

  it('lists only the tweets of that user', async () => {
    const { open } = setup()
    server.use(
      ...createTweetServer([aTweet({ content: 'from Bob' }), aTweet({ author: ADA, content: 'from Ada' })]).handlers,
    )
    open()

    const tweets = within(await screen.findByRole('region', { name: 'Tweets' }))
    expect(await tweets.findByText('from Bob')).toBeInTheDocument()
    expect(tweets.queryByText('from Ada')).not.toBeInTheDocument()
  })

  it('says when that user has written nothing', async () => {
    setup().open()

    expect(await screen.findByText('@bob todavía no publicó nada.')).toBeInTheDocument()
  })

  it('shows on your home the tweets of someone you just followed', async () => {
    const { open } = setup({ route: '/' })
    const tweets = createTweetServer()
    server.use(...tweets.handlers)
    const view = open()
    await screen.findByText(/Todavía no hay tweets/)

    await view.goTo('/u/bob')
    await userEvent.click(await button('Seguir a @bob'))
    await button('Dejar de seguir a @bob')
    tweets.state.tweets = [aTweet({ content: 'from Bob' })]
    await view.goTo('/')

    expect(await screen.findByText('from Bob')).toBeInTheDocument()
  })

  it('has tabs for the tweets, the followers and the followed, kept in the address', async () => {
    const { users, open } = setup()
    users.follow('cleo', 'bob')
    users.follow('bob', 'ada')
    const view = open()
    expect(await screen.findByRole('region', { name: 'Tweets' })).toBeInTheDocument()
    expect(await tab('Tweets')).toHaveAttribute('aria-current', 'page')

    await userEvent.click(await tab('Seguidores'))
    expect(await people('Seguidores')).toEqual(['/u/cleo'])
    await view.expectUrl('/u/bob?tab=followers')
    expect(await tab('Seguidores')).toHaveAttribute('aria-current', 'page')

    await userEvent.click(await tab('Seguidos'))
    expect(await people('Seguidos')).toEqual(['/u/ada'])
    await view.expectUrl('/u/bob?tab=following')
  })

  it('brings more followers when asked', async () => {
    const { users, open } = setup({ route: '/u/bob?tab=followers', pageSize: 1 })
    users.follow('cleo', 'bob')
    users.follow('ada', 'bob')
    open()
    expect(await people('Seguidores')).toEqual(['/u/ada'])

    await userEvent.click(await button('Cargar más'))

    await screen.findByRole('link', { name: /Cleo Paz/ })
    expect(await people('Seguidores')).toEqual(['/u/ada', '/u/cleo'])
  })

  it('keeps on your list someone you just unfollowed, so it can be undone', async () => {
    const { users, open } = setup({ route: '/u/ada?tab=following' })
    users.follow('ada', 'bob')
    open()

    await userEvent.click(await button('Dejar de seguir a @bob'))

    expect(await button('Seguir a @bob')).toBeInTheDocument()
    await waitFor(async () => expect(await counters()).toContain('0 seguidos'))
    expect(await people('Seguidos')).toEqual(['/u/bob'])
  })

  describe('your own', () => {
    const bio = () => screen.findByRole('textbox', { name: 'Bio' })

    it('edits the bio, which is not offered on other profiles', async () => {
      const { users, open } = setup({ route: '/u/ada' })
      const view = open()

      await userEvent.click(await button('Editar bio'))
      expect(await bio()).toHaveFocus()
      await userEvent.type(await bio(), '  Primera programadora ')
      await userEvent.click(await button('Guardar'))

      expect(await screen.findByText('Primera programadora')).toBeInTheDocument()
      expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
      expect(await button('Editar bio')).toHaveFocus()
      expect(users.calls).toContain('PATCH /users/me')

      await view.goTo('/u/bob')
      await button('Seguir a @bob')
      expect(screen.queryByRole('button', { name: 'Editar bio' })).not.toBeInTheDocument()
    })

    it('counts your tweets again when you delete one or publish another', async () => {
      const { users, open } = setup({ route: '/u/ada' })
      users.add({ ...ADA, tweetsCount: 1 })
      server.use(...createTweetServer([aTweet({ author: ADA, content: 'from Ada' })]).handlers)
      const view = open()
      await screen.findByText('from Ada')
      expect(await counters()).toContain('1 tweet')

      users.add({ ...ADA, tweetsCount: 0 })
      await userEvent.click(await button('Borrar'))
      await userEvent.click(await button('Sí, borrar'))
      await waitFor(async () => expect(await counters()).toContain('0 tweets'))
      expect(screen.queryByText('from Ada')).not.toBeInTheDocument()

      await view.goTo('/')
      users.add({ ...ADA, tweetsCount: 1 })
      await userEvent.type(screen.getByRole('textbox'), 'again')
      await userEvent.click(await button('Publicar'))
      await screen.findByText('again')
      await view.goTo('/u/ada')
      await waitFor(async () => expect(await counters()).toContain('1 tweet'))
    })

    it('cancels without saving', async () => {
      const { users, open } = setup({ route: '/u/ada' })
      open()

      await userEvent.click(await button('Editar bio'))
      await userEvent.type(await bio(), 'borrador')
      await userEvent.click(await button('Cancelar'))

      expect(screen.queryByText('borrador')).not.toBeInTheDocument()
      expect(await button('Editar bio')).toHaveFocus()
      expect(users.calls).not.toContain('PATCH /users/me')
    })

    it('counts up to 160 characters like the server, an emoji as one', async () => {
      const { users, open } = setup({ route: '/u/ada' })
      open()
      await userEvent.click(await button('Editar bio'))

      await userEvent.click(await bio())
      await userEvent.paste('😀'.repeat(161))
      expect(screen.getByText('161/160')).toBeInTheDocument()
      await userEvent.click(await button('Guardar'))
      expect(await screen.findByRole('alert')).toHaveTextContent('hasta 160 caracteres')
      expect(users.calls).not.toContain('PATCH /users/me')

      await userEvent.clear(await bio())
      await userEvent.paste('😀'.repeat(160))
      await userEvent.click(await button('Guardar'))
      expect(await screen.findByText('😀'.repeat(160))).toBeInTheDocument()
    })

    it('keeps what was written when saving fails', async () => {
      const { users, open } = setup({ route: '/u/ada' })
      users.failNext('PATCH /users/me', 500)
      open()

      await userEvent.click(await button('Editar bio'))
      await userEvent.type(await bio(), 'hola')
      await userEvent.click(await button('Guardar'))

      expect(await screen.findByRole('alert')).toHaveTextContent('req-500-0001')
      expect(await bio()).toHaveValue('hola')
    })
  })

  it('offers a visitor to sign in to follow', async () => {
    setup({ signedIn: false }).open()

    expect(await screen.findByRole('link', { name: 'Seguir a @bob' })).toHaveAttribute('href', '/login?next=%2Fu%2Fbob')
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('says when there is no such user', async () => {
    setup({ route: '/u/nobody' }).open()

    expect(await screen.findByText('No existe ningún usuario @nobody.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Seguidores' })).not.toBeInTheDocument()
  })

  it('shows an error with its id, and retries', async () => {
    const { users, open } = setup()
    users.failNext('GET /users/bob', 500)
    open()

    expect(await screen.findByRole('alert')).toHaveTextContent('req-500-0001')
    await userEvent.click(await button('Reintentar'))

    expect(await screen.findByRole('heading', { name: 'Bob Kahn' })).toBeInTheDocument()
  })
})
