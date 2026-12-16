import type { InfiniteData, UseInfiniteQueryResult } from '@tanstack/react-query'
import { formatApiError } from '../api/formatApiError'
import type { UserPage } from '../api/types'
import { secondaryButton } from './buttonStyles'
import { LoadError } from './LoadError'
import { UserRow } from './UserRow'

interface Props {
  /** Names the list for assistive technology. */
  label: string
  query: UseInfiniteQueryResult<InfiniteData<UserPage>>
  /** What to say when there is nobody. */
  empty: string
}

/** A paginated list of users, with its loading, empty and error states. */
export function UserList({ label, query, empty }: Props) {
  const users = query.data?.pages.flatMap((page) => page.items)
  if (!users) {
    if (query.isError) return <LoadError error={query.error} retry={() => void query.refetch()} />
    return (
      <p role="status" className="p-4 text-neutral-600">
        Cargando…
      </p>
    )
  }
  if (users.length === 0) return <p className="p-4 break-words text-neutral-600">{empty}</p>
  return (
    <>
      <ul aria-label={label} className="divide-y divide-neutral-200">
        {users.map((user) => (
          <li key={user.id}>
            <UserRow user={user} />
          </li>
        ))}
      </ul>
      {(query.hasNextPage || query.isError) && (
        <div className="flex flex-col items-center gap-3 border-t border-neutral-200 p-4">
          {query.isError && (
            <p role="alert" className="text-sm break-words text-red-700">
              {formatApiError(query.error)}
            </p>
          )}
          {query.hasNextPage && (
            <button
              type="button"
              aria-disabled={query.isFetchingNextPage}
              onClick={() => {
                if (!query.isFetchingNextPage) void query.fetchNextPage()
              }}
              className={secondaryButton}
            >
              {query.isFetchingNextPage ? 'Cargando…' : 'Cargar más'}
            </button>
          )}
        </div>
      )}
    </>
  )
}
