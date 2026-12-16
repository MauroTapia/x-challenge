/** One of the forms for visitors, /login unless told otherwise, with the page to come back to afterwards. `afterSignIn` checks it when it is used. */
export function loginPath(
  { pathname, search }: { pathname: string; search: string },
  form: '/login' | '/register' = '/login',
): string {
  return `${form}?next=${encodeURIComponent(pathname + search)}`
}

/** From one form for visitors to the other, keeping where to go afterwards (007, Q15). */
export function guestPath(path: '/login' | '/register', params: URLSearchParams): string {
  const next = params.get('next')
  return next ? `${path}?next=${encodeURIComponent(next)}` : path
}
