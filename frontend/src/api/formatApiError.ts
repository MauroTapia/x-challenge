import { ApiError } from './errors'

export const GENERIC_ERROR = 'Algo salió mal. Probá de nuevo en un momento.'
export const NETWORK_ERROR = 'No pudimos conectar con el servidor. Revisá tu conexión y probá de nuevo.'

/**
 * The message a screen shows for a failed API call (XI.7, FR-024). A Problem from the server is shown with its
 * `requestId`, so a user can quote it and we can find the request in the logs.
 */
export function formatApiError(error: unknown): string {
  if (error instanceof ApiError) {
    const { problem } = error
    if (!problem) {
      return GENERIC_ERROR
    }
    const message = problem.detail || problem.title || GENERIC_ERROR
    return problem.requestId ? `${message} (id: ${problem.requestId})` : message
  }
  if (error instanceof TypeError) {
    // fetch rejects with a TypeError when the network or CORS fails
    return NETWORK_ERROR
  }
  return GENERIC_ERROR
}
