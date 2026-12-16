import { safeNext } from './safeNext'

/** The pages for visitors. Someone signed in has nothing to do there. */
export const GUEST_PATHS = ['/login', '/register']

/** Whether the router would take this path to one of them: it ignores case and a trailing slash. */
export function isGuestPath(pathname: string): boolean {
  return GUEST_PATHS.includes(pathname.toLowerCase().replace(/\/+$/, ''))
}

/**
 * Where to go once signed in: `next` if it is a page of this site (001, Q17) and not a form for visitors, which would
 * only send them on again; home otherwise. Call it when redirecting, not when reading the URL (007, Q15): that is the
 * moment a bad value would do harm.
 */
export function afterSignIn(next: string | null): string {
  const path = safeNext(next)
  return isGuestPath(new URL(path, 'http://localhost').pathname) ? '/' : path
}
