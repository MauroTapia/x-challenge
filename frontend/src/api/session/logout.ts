import { api } from '../client'
import { ApiError } from '../errors'
import { tokenStore } from '../tokenStore'
import { broadcastLogout } from './broadcast'
import { withAuthLock } from './withAuthLock'

type ApiClient = typeof api

/**
 * Signs out this device (Q2, Q18, Q23). Runs inside the auth lock so it never crosses a refresh in flight, then
 * tells the other tabs. The local session ends even if the server call fails; the error is rethrown so the
 * screen can say the server may still hold the session (the refresh cookie could sign the user back in on
 * reload).
 */
export async function logout(client: ApiClient = api): Promise<void> {
  try {
    await withAuthLock(async () => {
      try {
        const { error, response } = await client.POST('/auth/logout')
        if (!response.ok) {
          throw new ApiError(response.status, error)
        }
      } finally {
        tokenStore.set(null)
      }
    })
  } finally {
    broadcastLogout()
  }
}
