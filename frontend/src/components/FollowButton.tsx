import { Link, useLocation } from 'react-router-dom'
import { formatApiError } from '../api/formatApiError'
import type { SessionUser } from '../api/session/refreshCoordinator'
import type { UserSummary } from '../api/types'
import { useFollow, useProfile } from '../api/users'
import { loginPath } from '../auth/loginPath'
import { useAuth } from '../auth/useAuth'

const shape =
  'rounded-full border px-4 py-2 text-sm font-semibold whitespace-nowrap focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-700'
const filled = `${shape} border-sky-700 bg-sky-700 text-white hover:bg-sky-800`
const outlined = `${shape} border-neutral-500 bg-white hover:bg-neutral-100`

/** Follow or unfollow `user`. A visitor is sent to sign in, and back here. Nothing on your own account. */
export function FollowButton({ user }: { user: UserSummary }) {
  const { status, user: viewer } = useAuth()
  const location = useLocation()
  if (viewer) return viewer.id === user.id ? null : <Toggle user={user} viewer={viewer} />
  if (status !== 'anonymous') return null
  return (
    <Link to={loginPath(location)} aria-label={`Seguir a @${user.username}`} className={filled}>
      Seguir
    </Link>
  )
}

/**
 * Whether you follow them comes from their profile: the items of a `UserPage` do not say. That is one request per row,
 * shared with the profile page through the cache.
 */
function Toggle({ user: { username }, viewer }: { user: UserSummary; viewer: SessionUser }) {
  const { data: profile } = useProfile(username)
  const follow = useFollow(username, viewer.username)
  if (!profile) return null
  const text = profile.followedByMe ? 'Dejar de seguir' : 'Seguir'
  return (
    <div className="flex shrink-0 flex-col items-end gap-1">
      <button
        type="button"
        aria-label={`${text} a @${username}`}
        aria-disabled={follow.isPending} // not `disabled`, which would take the focus away
        onClick={() => {
          if (!follow.isPending) follow.mutate(!profile.followedByMe)
        }}
        className={`${profile.followedByMe ? outlined : filled} aria-disabled:opacity-60`}
      >
        {text}
      </button>
      {follow.isError && (
        <p role="alert" className="max-w-40 text-right text-xs break-words text-red-700">
          {formatApiError(follow.error)}
        </p>
      )}
    </div>
  )
}
