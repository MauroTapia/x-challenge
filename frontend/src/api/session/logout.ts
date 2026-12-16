import type { Client } from 'openapi-fetch'
import { ApiError } from '../errors'
import { retryDelay, shouldRetry } from '../retry'
import type { paths } from '../schema'

/** Resolves after `ms`, or rejects with the signal's reason if it aborts first. */
export type Wait = (ms: number, signal: AbortSignal) => Promise<void>

export const wait: Wait = (ms, signal) =>
  new Promise((resolve, reject) => {
    const giveUp = () => {
      clearTimeout(timer)
      reject(signal.reason)
    }
    const timer = setTimeout(() => {
      signal.removeEventListener('abort', giveUp)
      resolve()
    }, ms)
    if (signal.aborted) giveUp()
    else signal.addEventListener('abort', giveUp, { once: true })
  })

/**
 * Closes on the server the session of this browser's cookie. It is idempotent, so a transient failure is retried, at
 * most twice (007, Q16; XIII.1 to XIII.3). Call it holding the auth lock, retries included: a retry that came after
 * someone else signed in would close their session, because the cookie would be theirs.
 */
export async function closeSessionOnServer(client: Client<paths>, signal: AbortSignal, pause: Wait): Promise<void> {
  for (let failures = 0; ; failures++) {
    try {
      // keepalive: the page may go away before this is done. It only helps once the request is out: see pendingLogout.
      const { error, response } = await client.POST('/auth/logout', { signal, keepalive: true })
      if (!response.ok) throw new ApiError(response.status, error)
      return
    } catch (error) {
      if (!shouldRetry(failures, error)) throw error
      await pause(retryDelay(failures), signal)
    }
  }
}
