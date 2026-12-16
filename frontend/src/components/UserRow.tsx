import { Link } from 'react-router-dom'
import type { UserSummary } from '../api/types'
import { Avatar } from './Avatar'
import { FollowButton } from './FollowButton'

/** One user in a list: who they are, which leads to their profile, and the button to follow them. */
export function UserRow({ user }: { user: UserSummary }) {
  return (
    <div className="flex items-center gap-3 px-4 py-3">
      <Link
        to={`/u/${user.username}`}
        className="flex min-w-0 flex-1 items-center gap-3 rounded-lg focus-visible:outline-2 focus-visible:outline-sky-700"
      >
        <Avatar displayName={user.displayName} username={user.username} />
        <span className="min-w-0 leading-tight">
          <span className="block truncate font-semibold">{user.displayName}</span>{' '}
          <span className="block truncate text-sm text-neutral-600">@{user.username}</span>
        </span>
      </Link>
      <FollowButton user={user} />
    </div>
  )
}
