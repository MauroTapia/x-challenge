import createClient, { type Middleware } from 'openapi-fetch'
import type { paths } from './schema'
import { tokenStore } from './tokenStore'

export const API_BASE_URL = `${import.meta.env.VITE_API_BASE_URL ?? ''}/api/v1`

export const authMiddleware: Middleware = {
  onRequest({ request }) {
    const token = tokenStore.get()
    if (token) {
      request.headers.set('Authorization', `Bearer ${token}`)
    }
    return request
  },
}

/** Typed client generated from contracts/openapi.yaml. Paths, params and bodies are checked at compile time. */
export function createApiClient(baseUrl = API_BASE_URL) {
  const client = createClient<paths>({
    baseUrl,
    credentials: 'include',
    // Resolve fetch at call time so test doubles (MSW) and polyfills installed later are honoured.
    fetch: (request) => globalThis.fetch(request),
  })
  client.use(authMiddleware)
  return client
}

export const api = createApiClient()
