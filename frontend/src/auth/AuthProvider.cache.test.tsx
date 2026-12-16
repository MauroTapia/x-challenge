import { useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { act, screen, waitFor } from '@testing-library/react'

import { memo, useState } from 'react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { createApi, type Api } from '../api/client'
import { tokenStore } from '../api/tokenStore'
import { ADA, BOB, BOB_PASSWORD, createAuthServer, type AuthServer } from '../test/authServer'
import { API } from '../test/handlers'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import type { AuthContextValue } from './authContext'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './useAuth'

const BOB_LOGIN = { email: 'bob@example.com', password: BOB_PASSWORD }

/** 007, Q5: nothing loaded for one user is shown to, or reused for, the next. */
describe('AuthProvider: data between users', () => {
  let auth: AuthServer
  let api: Api
  let value: AuthContextValue
  let mounts: number
  let queryClient: QueryClient
  /** Holds the next answer. */
  let held: Promise<void> | undefined

  beforeEach(() => {
    auth = createAuthServer()
    api = createApi(API)
    mounts = 0
    held = undefined
    server.use(...auth.handlers)
  })

  afterEach(() => tokenStore.set(null))

  /**
   * A page as the features write them: its query key does not name the user, and it does not read the session, so React
   * has no reason of its own to render it again when the user changes.
   */
  const Page = memo(function Page() {
    const [mount] = useState(() => ++mounts)
    const { data } = useQuery({
      queryKey: ['private'],
      staleTime: Infinity, // the worst case: whatever is cached is never asked for again
      queryFn: async () => {
        const owner = names.get(api.session.userId()) ?? 'visitor'
        const wait = held
        held = undefined
        await wait
        return `data of ${owner}`
      },
    })
    return (
      <>
        <p>{data ?? 'nothing yet'}</p>
        <p>mount {mount}</p>
        <input aria-label="Borrador" />
      </>
    )
  })
  const names = new Map<string | null, string>([
    [ADA.id, 'ada'],
    [BOB.id, 'bob'],
  ])

  /** As in the app, no page is rendered until the start-up says who is here (Q13). */
  function Gate() {
    value = useAuth()
    queryClient = useQueryClient()
    return value.status === 'loading' ? null : <Page />
  }

  function renderAsAda() {
    auth.signIn(ADA)
    renderWithProviders(
      <AuthProvider api={api}>
        <Gate />
      </AuthProvider>,
    )
  }

  async function adaSeesHerData() {
    renderAsAda()
    expect(await screen.findByText('data of ada')).toBeInTheDocument()
  }

  it("loads Bob's data when he signs in after Ada, instead of reusing hers", async () => {
    await adaSeesHerData()

    await act(() => value.logout())
    await act(() => value.login(BOB_LOGIN))

    expect(await screen.findByText('data of bob')).toBeInTheDocument()
    expect(screen.queryByText('data of ada')).not.toBeInTheDocument()
  })

  it("loads Bob's data when renewing Ada's session returns the one he opened in another tab", async () => {
    await adaSeesHerData()
    auth.signIn(BOB)

    await act(async () => void (await api.session.refreshOnce()))

    expect(await screen.findByText('data of bob')).toBeInTheDocument()
  })

  it.each([
    [
      'the session expires',
      async () => {
        auth.state.refreshFailure = 401
        await api.session.refreshOnce().catch(() => undefined)
      },
    ],
    [
      'another tab signs out',
      async () => {
        const otherTab = new BroadcastChannel('auth')
        otherTab.postMessage({ type: 'logout' })
        await waitFor(() => expect(api.session.userId()).toBeNull())
        otherTab.close()
      },
    ],
    ['the user signs out here', () => value.logout()],
  ])('forgets the data when %s', async (_case, end) => {
    await adaSeesHerData()

    await act(end)

    expect(await screen.findByText('data of visitor')).toBeInTheDocument()
    expect(screen.queryByText('data of ada')).not.toBeInTheDocument()
  })

  it("does not show Bob an answer to Ada's that arrives late", async () => {
    let releaseAda!: () => void
    held = new Promise<void>((resolve) => (releaseAda = resolve))
    renderAsAda()
    await waitFor(() => expect(held).toBeUndefined()) // her request is on its way

    await act(() => value.logout())
    await act(() => value.login(BOB_LOGIN))
    await act(async () => releaseAda())

    expect(await screen.findByText('data of bob')).toBeInTheDocument()
    expect(screen.queryByText('data of ada')).not.toBeInTheDocument()
  })

  it('does not leave what Ada was writing for Bob', async () => {
    await adaSeesHerData()
    await userEvent.type(screen.getByLabelText('Borrador'), 'querido diario')

    await act(() => value.logout())
    await act(() => value.login(BOB_LOGIN))

    expect(screen.getByLabelText('Borrador')).toHaveValue('')
  })

  it('keeps the data and the page when the session of the same user is renewed', async () => {
    await adaSeesHerData()
    const mountBefore = screen.getByText(/mount/).textContent

    await act(async () => void (await api.session.refreshOnce()))

    expect(screen.getByText('data of ada')).toBeInTheDocument()
    expect(queryClient.getQueryData(['private'])).toBe('data of ada')
    expect(screen.getByText(/mount/)).toHaveTextContent(mountBefore ?? '')
  })
})
