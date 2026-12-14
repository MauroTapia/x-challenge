// The access token lives only in memory (never localStorage); the refresh token is an httpOnly cookie.
let accessToken: string | null = null

export const tokenStore = {
  get: () => accessToken,
  set: (token: string | null) => {
    accessToken = token
  },
}
