import createClient, { type Middleware } from 'openapi-fetch'
import type { paths } from './schema'
import { createRefreshCoordinator, type RefreshCoordinator, type SessionOptions } from './session/refreshCoordinator'
import { tokenStore } from './tokenStore'

export const API_BASE_URL = `${import.meta.env.VITE_API_BASE_URL ?? ''}/api/v1`

/** Contract paths under /auth/* authenticate by cookie or body; the server ignores a bearer there (R6). */
export const isAuthPath = (schemaPath: string) => schemaPath.startsWith('/auth/')

/**
 * Every request gets a fresh `X-Request-Id` (XI.7, FR-024) and, outside `/auth/*`, the bearer.
 *
 * A 401 to a request that carried a bearer (Q16, XIII.4): the request was cloned before sending, the session
 * is refreshed once (shared by concurrent 401s, inside the auth lock) and the clone is replayed once with the
 * new token, straight through fetch so it is never intercepted again. A 401 on the replay ends the session.
 * A request belongs to whoever made it (007, H1): it keeps the user id it left with, and is replayed only while that
 * user's session is the one open here. Another user may have signed in meanwhile, or the refresh may return the
 * session that another tab opened; then the original 401 is returned. For the same reason, a 401 on a replay ends the
 * session only if it is still the one the replay used.
 * If the refresh fails, the original response is returned: on 401 the coordinator has already ended the
 * session; on a network error or 5xx the session is kept and the caller shows the original error (Q17).
 */
export function createAuthMiddleware(session: RefreshCoordinator): Middleware {
  const sent = new WeakMap<Request, { replay: Request; token: string; userId: string | null }>()
  return {
    onRequest({ request, schemaPath }) {
      request.headers.set('X-Request-Id', crypto.randomUUID())
      const token = tokenStore.get()
      if (token && !isAuthPath(schemaPath)) {
        request.headers.set('Authorization', `Bearer ${token}`)
        sent.set(request, { replay: request.clone(), token, userId: session.userId() })
      }
      return request
    },
    async onResponse({ request, response }) {
      const original = sent.get(request)
      sent.delete(request)
      if (response.status !== 401 || !original) {
        return response
      }
      if (tokenStore.get() === original.token) {
        try {
          await session.refreshOnce()
        } catch {
          // Handled (Q17): SessionExpiredError already ended the session; any other failure keeps it.
          // Either way the caller gets the original 401 with its requestId.
          return response
        }
      }
      // else another request already renewed the token while this one was in flight: just replay
      const newToken = tokenStore.get()
      if (!newToken || session.userId() !== original.userId) {
        return response
      }
      const { replay } = original
      replay.headers.set('Authorization', `Bearer ${newToken}`)
      replay.headers.set('X-Request-Id', crypto.randomUUID())
      const replayed = await globalThis.fetch(replay)
      if (replayed.status === 401 && tokenStore.get() === newToken) {
        session.end('expired') // no second refresh (Q16)
      }
      return replayed
    },
  }
}

/** Typed client generated from contracts/openapi.yaml, with its session. */
export function createApi(baseUrl = API_BASE_URL, options: SessionOptions = {}) {
  const client = createClient<paths>({
    baseUrl,
    credentials: 'include',
    // Resolve fetch at call time so test doubles (MSW) and polyfills installed later are honoured.
    fetch: (request) => globalThis.fetch(request),
  })
  const session = createRefreshCoordinator(client, options)
  client.use(createAuthMiddleware(session))
  return { client, session }
}

export type Api = ReturnType<typeof createApi>

/** A typed client with its own session. Paths, params and bodies are checked at compile time. */
export function createApiClient(baseUrl = API_BASE_URL) {
  return createApi(baseUrl).client
}

const app = createApi()
export const api = app.client
export const session = app.session
export const defaultApi: Api = app
