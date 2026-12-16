/** /login, with the page to come back to afterwards. `afterSignIn` checks it when it is used. */
export function loginPath({ pathname, search }: { pathname: string; search: string }): string {
  return `/login?next=${encodeURIComponent(pathname + search)}`
}
