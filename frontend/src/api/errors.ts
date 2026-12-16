import type { Problem } from './types'

/** True for an RFC 7807 body as the backend sends it; false for anything else, such as a proxy's HTML page. */
export function isProblem(body: unknown): body is Problem {
  return (
    typeof body === 'object' &&
    body !== null &&
    typeof (body as Problem).status === 'number' &&
    typeof (body as Problem).title === 'string'
  )
}

/**
 * A non-2xx API response. Query and mutation functions throw it so retries and UI can read the status.
 * `problem` is set only when the body really is a Problem: a 502/504 from a proxy comes as HTML.
 */
export class ApiError extends Error {
  readonly status: number
  readonly problem?: Problem

  constructor(status: number, body?: unknown) {
    const problem = isProblem(body) ? body : undefined
    super(problem?.detail ?? problem?.title ?? `HTTP ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

/**
 * The request never got an answer: offline, DNS, connection reset, or a session call that gave up
 * (`AuthTimeoutError`). `fetch` signals it with a `TypeError`; this is the only place that knows.
 */
export function isNetworkError(error: unknown): boolean {
  return error instanceof TypeError
}
