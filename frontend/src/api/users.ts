import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useApi } from './apiContext'
import { idempotentMutationRetry } from './retry'
import type { UserPage, UserProfile } from './types'
import { unwrap } from './unwrap'

export type FollowListKind = 'followers' | 'following'

/** Usernames ignore case in the API, so /u/Ada and /u/ada share their entries. */
export const userKeys = {
  profile: (username: string) => ['users', 'profile', username.toLowerCase()] as const,
  list: (username: string, kind: FollowListKind) => ['users', kind, username.toLowerCase()] as const,
  search: (text: string) => ['users', 'search', text] as const,
}

export function useProfile(username: string, { enabled = true }: { enabled?: boolean } = {}) {
  const api = useApi()
  return useQuery({
    queryKey: userKeys.profile(username),
    queryFn: ({ signal }) => unwrap(api.GET('/users/{username}', { params: { path: { username } }, signal })),
    enabled,
  })
}

const pages = {
  initialPageParam: undefined as string | undefined,
  getNextPageParam: (last: UserPage) => last.nextCursor ?? undefined,
}

/** `text` already trimmed; nothing is asked while it is empty or not `enabled`. */
export function useUserSearch(text: string, { enabled = true }: { enabled?: boolean } = {}) {
  const api = useApi()
  return useInfiniteQuery({
    ...pages,
    queryKey: userKeys.search(text),
    queryFn: ({ pageParam: cursor, signal }) =>
      unwrap(api.GET('/users', { params: { query: { q: text, cursor } }, signal })),
    enabled: enabled && text !== '',
  })
}

export function useFollowList(username: string, kind: FollowListKind) {
  const api = useApi()
  return useInfiniteQuery({
    ...pages,
    queryKey: userKeys.list(username, kind),
    queryFn: ({ pageParam: cursor, signal }) => {
      const params = { path: { username }, query: { cursor } }
      return unwrap(
        kind === 'followers'
          ? api.GET('/users/{username}/followers', { params, signal })
          : api.GET('/users/{username}/following', { params, signal }),
      )
    },
  })
}

/**
 * Follows (`true`) or unfollows (`false`) `username` as `viewer`. Once the server agrees the button and the counter change
 * at once, and the profiles are read again in the background in case something else changed too.
 */
export function useFollow(username: string, viewer: string) {
  const api = useApi()
  const queryClient = useQueryClient()
  return useMutation({
    ...idempotentMutationRetry,
    mutationFn: (follow: boolean) => {
      const params = { path: { username } }
      return unwrap(
        follow ? api.POST('/users/{username}/follow', { params }) : api.DELETE('/users/{username}/follow', { params }),
      )
    },
    onSuccess: (_, follow) => {
      queryClient.setQueryData<UserProfile>(userKeys.profile(username), (profile) =>
        profile && profile.followedByMe !== follow
          ? { ...profile, followedByMe: follow, followersCount: profile.followersCount + (follow ? 1 : -1) }
          : profile,
      )
      void queryClient.invalidateQueries({ queryKey: userKeys.profile(username) })
      void queryClient.invalidateQueries({ queryKey: userKeys.profile(viewer) })
      void queryClient.invalidateQueries({ queryKey: userKeys.list(username, 'followers') })
      // Not read again while it is on screen: the row would vanish under the finger, with no way to undo.
      void queryClient.invalidateQueries({ queryKey: userKeys.list(viewer, 'following'), refetchType: 'none' })
    },
  })
}

/** Never retried on its own (constitution XIII.1). */
export function useUpdateBio() {
  const api = useApi()
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (bio: string) => unwrap(api.PATCH('/users/me', { body: { bio } })),
    onSuccess: (profile) => queryClient.setQueryData(userKeys.profile(profile.username), profile),
  })
}
