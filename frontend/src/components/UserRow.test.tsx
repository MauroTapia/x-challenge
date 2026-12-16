import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it } from 'vitest'
import { tokenStore } from '../api/tokenStore'
import { ADA, BOB, createAuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { renderSession } from '../test/renderSession'
import { server } from '../test/server'
import { createUsersServer } from '../test/usersServer'
import { UserRow } from './UserRow'

describe('UserRow', () => {
  afterEach(() => tokenStore.set(null))

  function setup({ signedIn = true } = {}) {
    const auth = createAuthServer()
    if (signedIn) auth.signIn()
    const users = createUsersServer(auth)
    users.add(BOB)
    return {
      auth,
      users,
      show: (user = BOB) => renderSession(<UserRow user={user} />, { route: '/search?q=b', auth, users }),
    }
  }

  const button = (name: string) => screen.findByRole('button', { name })

  it('shows who it is and leads to the profile', () => {
    setup().show()

    expect(screen.getByRole('link', { name: /Bob Kahn.*@bob/ })).toHaveAttribute('href', '/u/bob')
  })

  it('follows and unfollows', async () => {
    const { users, show } = setup()
    show()

    await userEvent.click(await button('Seguir a @bob'))
    expect(await button('Dejar de seguir a @bob')).toHaveTextContent('Dejar de seguir')
    expect(users.calls).toContain('POST /users/bob/follow')

    await userEvent.click(await button('Dejar de seguir a @bob'))
    expect(await button('Seguir a @bob')).toBeInTheDocument()
    expect(users.calls).toContain('DELETE /users/bob/follow')
  })

  it('knows that you already follow them', async () => {
    const { users, show } = setup()
    users.follow('ada', 'bob')
    show()

    expect(await button('Dejar de seguir a @bob')).toBeInTheDocument()
  })

  it('says why a follow failed, with the request id, and stays as it was', async () => {
    const { users, show } = setup()
    users.failNext('POST /users/bob/follow', 500)
    show()

    await userEvent.click(await button('Seguir a @bob'))

    expect(await screen.findByRole('alert')).toHaveTextContent('req-500-0001')
    await userEvent.click(await button('Seguir a @bob'))
    expect(await button('Dejar de seguir a @bob')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('sends nothing more while a follow is on its way', async () => {
    const { users, show } = setup()
    show()
    let answer!: () => void
    const answered = new Promise<void>((resolve) => (answer = resolve))
    let requests = 0
    server.use(
      http.post(`${API}/users/bob/follow`, async () => {
        requests += 1
        users.follow('ada', 'bob')
        await answered
        return new HttpResponse(null, { status: 204 })
      }),
    )

    await userEvent.dblClick(await button('Seguir a @bob'))
    answer()

    expect(await button('Dejar de seguir a @bob')).toBeInTheDocument()
    expect(requests).toBe(1)
    expect(users.calls.filter((call) => call.endsWith('/follow'))).toEqual([])
  })

  it('does not offer to follow yourself', async () => {
    const { users, show } = setup()
    const view = show(ADA)

    await waitFor(() => expect(view.tab.session.status).toBe('authenticated'))
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(users.calls).toEqual([])
  })

  it('sends a visitor to sign in and back, without asking who they follow', async () => {
    const { users, show } = setup({ signedIn: false })
    show()

    expect(await screen.findByRole('link', { name: 'Seguir a @bob' })).toHaveAttribute(
      'href',
      '/login?next=%2Fsearch%3Fq%3Db',
    )
    expect(users.calls).toEqual([])
  })
})
