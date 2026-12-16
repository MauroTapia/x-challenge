import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { SessionGate } from '../auth/SessionGate'
import { BOB, createAuthServer } from '../test/authServer'
import { renderSession } from '../test/renderSession'
import { createUsersServer } from '../test/usersServer'
import { SearchPage } from './SearchPage'

describe('SearchPage', () => {
  afterEach(() => tokenStore.set(null))

  function setup({ route = '/search', pageSize = 20, signedIn = true } = {}) {
    const auth = createAuthServer()
    if (signedIn) auth.signIn()
    const users = createUsersServer(auth, { pageSize })
    users.add(BOB)
    for (const n of [1, 2, 3]) users.add({ username: `dev_${n}`, displayName: `Dev ${n}` })
    return {
      users,
      open: () =>
        renderSession(
          <SessionGate>
            <SearchPage />
          </SessionGate>,
          { route, auth, users },
        ),
    }
  }

  const input = () => screen.findByRole('searchbox', { name: 'Buscar usuarios' })
  const results = async () =>
    within(await screen.findByRole('list', { name: 'Resultados' }))
      .getAllByRole('listitem')
      .map((item) => within(item).getAllByRole('link')[0]!.getAttribute('href'))
  const searches = (calls: string[]) => calls.filter((call) => call.startsWith('GET /users?'))

  it('asks for nothing until there is something to search', async () => {
    const { users, open } = setup()
    const view = open()

    await userEvent.type(await input(), '   {Enter}')

    await view.expectUrl('/search')
    expect(searches(users.calls)).toEqual([])
  })

  it('finds users, and keeps the search in the address', async () => {
    const view = setup().open()

    await userEvent.type(await input(), '  Bob K{Enter}')

    expect(await results()).toEqual(['/u/bob'])
    await view.expectUrl('/search?q=Bob+K')
  })

  it('searches what the address says, and follows it back', async () => {
    const view = setup({ route: '/search?q=bob' }).open()
    expect(await results()).toEqual(['/u/bob'])
    expect(await input()).toHaveValue('bob')

    await userEvent.clear(await input())
    await userEvent.type(await input(), 'dev{Enter}')
    await screen.findByRole('link', { name: /Dev 1/ })
    await view.back()

    expect(await input()).toHaveValue('bob')
    expect(await results()).toEqual(['/u/bob'])
  })

  it('brings the next page when asked, until there are no more', async () => {
    const { users, open } = setup({ route: '/search?q=dev', pageSize: 2 })
    open()
    expect(await results()).toEqual(['/u/dev_1', '/u/dev_2'])

    await userEvent.click(screen.getByRole('button', { name: 'Cargar más' }))

    await screen.findByRole('link', { name: /Dev 3/ })
    expect(await results()).toEqual(['/u/dev_1', '/u/dev_2', '/u/dev_3'])
    expect(searches(users.calls)).toEqual(['GET /users?q=dev', 'GET /users?q=dev&cursor=c2'])
    expect(screen.queryByRole('button', { name: 'Cargar más' })).not.toBeInTheDocument()
  })

  it('keeps what it has when the next page fails, and can try again', async () => {
    const { users, open } = setup({ route: '/search?q=dev', pageSize: 2 })
    open()
    await results()
    users.failNext('GET /users', 500)

    await userEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('req-500-0001')
    expect(await results()).toHaveLength(2)

    await userEvent.click(screen.getByRole('button', { name: 'Cargar más' }))
    await screen.findByRole('link', { name: /Dev 3/ })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('says when nobody matches', async () => {
    setup({ route: '/search?q=zzz' }).open()

    expect(await screen.findByText('No encontramos a nadie con “zzz”.')).toBeInTheDocument()
  })

  it('shows an error with its id, and retries', async () => {
    const { users, open } = setup({ route: '/search?q=bob' })
    users.failNext('GET /users', 500)
    open()

    expect(await screen.findByRole('alert')).toHaveTextContent('req-500-0001')
    await userEvent.click(screen.getByRole('button', { name: 'Reintentar' }))

    expect(await results()).toEqual(['/u/bob'])
  })

  it('accepts 50 characters, counted like the server, and no more', async () => {
    const { users, open } = setup()
    open()

    await userEvent.type(await input(), `${'😀'.repeat(51)}{Enter}`)
    expect(await screen.findByRole('alert')).toHaveTextContent('Hasta 50 caracteres')
    expect(searches(users.calls)).toEqual([])

    await userEvent.clear(await input())
    await userEvent.type(await input(), `${'😀'.repeat(50)}{Enter}`)
    expect(await screen.findByText(/No encontramos a nadie/)).toBeInTheDocument()
  })

  it('follows someone from the results', async () => {
    const { users, open } = setup({ route: '/search?q=bob' })
    open()

    await userEvent.click(await screen.findByRole('button', { name: 'Seguir a @bob' }))

    expect(await screen.findByRole('button', { name: 'Dejar de seguir a @bob' })).toBeInTheDocument()
    expect(users.calls).toContain('POST /users/bob/follow')
  })

  it('works for a visitor', async () => {
    setup({ route: '/search?q=bob', signedIn: false }).open()

    expect(await results()).toEqual(['/u/bob'])
  })
})
