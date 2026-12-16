import { ApiError } from './errors'

/** The body of a 2xx answer. Anything else is thrown as an `ApiError`, which is what TanStack Query and the screens need. */
export async function unwrap<T>(call: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const { data, error, response } = await call
  if (!response.ok) throw new ApiError(response.status, error)
  return data as T
}
