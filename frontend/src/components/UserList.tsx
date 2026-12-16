import type { InfiniteData, UseInfiniteQueryResult } from '@tanstack/react-query'
import { formatApiError } from '../api/formatApiError'
import type { UserPage } from '../api/types'
import { UserRow } from './UserRow'

const action =
  'rounded-full border border-neutral-500 bg-white px-4 py-2 text-sm font-semibold hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-700 aria-disabled:opacity-60'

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
  const alert = query.isError && (
    <p role="alert" className="text-sm break-words text-red-700">
      {formatApiError(query.error)}
    </p>
  )
  if (!users) {
    if (!alert) {
      return (
        <p role="status" className="p-4 text-neutral-600">
          Cargando…
        </p>
      )
    }
    return (
      <div className="space-y-3 p-4">
        {alert}
        <button type="button" onClick={() => void query.refetch()} className={action}>
          Reintentar
        </button>
      </div>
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
      {(query.hasNextPage || alert) && (
        <div className="flex flex-col items-center gap-3 border-t border-neutral-200 p-4">
          {alert}
          {query.hasNextPage && (
            <button
              type="button"
              aria-disabled={query.isFetchingNextPage}
              onClick={() => {
                if (!query.isFetchingNextPage) void query.fetchNextPage()
              }}
              className={action}
            >
              {query.isFetchingNextPage ? 'Cargando…' : 'Cargar más'}
            </button>
          )}
        </div>
      )}
    </>
  )
}
