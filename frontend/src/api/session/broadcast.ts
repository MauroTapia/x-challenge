import { tokenStore } from '../tokenStore'

/**
 * Cross-tab logout (research R12, Q18). Only logout is broadcast; login and refresh are not. Browsers without
 * BroadcastChannel keep the other tabs signed in until their access token expires.
 */
export const AUTH_CHANNEL = 'auth'

type AuthMessage = { type: 'logout' }

const isLogout = (data: unknown): data is AuthMessage =>
  typeof data === 'object' && data !== null && (data as { type?: unknown }).type === 'logout'

export function broadcastLogout(): void {
  if (typeof BroadcastChannel === 'undefined') return
  const channel = new BroadcastChannel(AUTH_CHANNEL)
  channel.postMessage({ type: 'logout' } satisfies AuthMessage)
  channel.close()
}

/**
 * On a logout message from another tab: drops the access token, then calls `onLogout` so the app switches to
 * anonymous. No network call. Returns a function that stops listening.
 */
export function listenForLogout(onLogout: () => void): () => void {
  if (typeof BroadcastChannel === 'undefined') return () => undefined
  const channel = new BroadcastChannel(AUTH_CHANNEL)
  channel.onmessage = (event: MessageEvent<unknown>) => {
    if (!isLogout(event.data)) return
    tokenStore.set(null)
    onLogout()
  }
  return () => channel.close()
}
