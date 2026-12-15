/**
 * The `next` return path after sign-in, only if it stays on this site (Q17: an open redirect otherwise).
 * Accepted: starts with one `/`, no `\`, no control characters (browsers drop tabs and newlines from URLs,
 * so `/\t/evil` would become `//evil`). Anything else: `/`.
 */
export function safeNext(next: string | null | undefined): string {
  if (!next || !next.startsWith('/') || next.startsWith('//')) return '/'
  // eslint-disable-next-line no-control-regex
  if (next.includes('\\') || /[\u0000-\u001f\u007f]/.test(next)) return '/'
  return next
}
