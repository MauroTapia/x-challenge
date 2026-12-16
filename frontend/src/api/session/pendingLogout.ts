const KEY = 'logout-pending'

/**
 * A logout the server has not confirmed yet, kept in this browser so that the next page can finish it (007, Q16). It is
 * written in the click itself: the request has to wait for the auth lock, and the page may be gone before it is sent,
 * when `keepalive` has nothing to keep alive. Says nothing about who signed out. Where storage is blocked, a logout only
 * lasts as long as its page.
 */
export const pendingLogout = {
  mark: () => quietly(() => localStorage.setItem(KEY, '1')),
  clear: () => quietly(() => localStorage.removeItem(KEY)),
  exists: () => quietly(() => localStorage.getItem(KEY) !== null) ?? false,
}

function quietly<T>(touch: () => T): T | undefined {
  try {
    return touch()
  } catch {
    return undefined
  }
}
