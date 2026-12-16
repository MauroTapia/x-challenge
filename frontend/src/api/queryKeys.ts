export type FollowListKind = 'followers' | 'following'

/**
 * Keys of the cache, together because a change in one feature makes another one stale. No id of the viewer in them (007):
 * the cache is emptied when the user changes. Usernames ignore case in the API, so /u/Ada and /u/ada share their entries.
 */
export const userKeys = {
  profiles: ['users', 'profile'] as const,
  profile: (username: string) => ['users', 'profile', username.toLowerCase()] as const,
  list: (username: string, kind: FollowListKind) => ['users', kind, username.toLowerCase()] as const,
  search: (text: string) => ['users', 'search', text] as const,
}

/** Every list of tweets hangs from `all`, so a change to a tweet reaches all of them. */
export const tweetKeys = {
  all: ['tweets'] as const,
  timeline: ['tweets', 'timeline'] as const,
  byUser: (username: string) => ['tweets', 'user', username.toLowerCase()] as const,
}
