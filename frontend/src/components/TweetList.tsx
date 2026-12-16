import { useEffect, useRef, type ReactNode } from 'react'
import { formatApiError } from '../api/formatApiError'
import type { TweetFeed } from '../api/tweets'
import { TweetCard } from './TweetCard'

interface Props {
  /** `useTimeline()` or `useUserTweets(username)`. */
  feed: TweetFeed
  /** When there are no tweets at all. */
  emptyMessage: ReactNode
}

const button =
  'min-h-11 rounded-full border border-neutral-500 px-4 font-semibold hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-sky-700 disabled:opacity-60'

/** Tweets, newest first. The next page loads as the end comes near; the button is for whoever does not scroll. */
export function TweetList({ feed, emptyMessage }: Props) {
  const { data, error, isFetching, isFetchingNextPage, isFetchNextPageError, hasNextPage, fetchNextPage, refetch } =
    feed
  const end = useRef<HTMLButtonElement>(null)

  // Observing starts again after each request: the observer then reports the end if it is still near, so a short page,
  // or one that was cancelled (changeLists), does not stop the scroll. After a failure the user decides.
  const automatic = hasNextPage && !isFetching && !isFetchNextPageError
  useEffect(() => {
    if (!automatic || !end.current || !('IntersectionObserver' in window)) return
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((entry) => entry.isIntersecting)) void fetchNextPage({ cancelRefetch: false })
      },
      { rootMargin: '400px' },
    )
    observer.observe(end.current)
    return () => observer.disconnect()
  }, [automatic, fetchNextPage])

  if (!data) {
    if (!error || isFetching) {
      return (
        <p role="status" className="p-4 text-neutral-600">
          Cargando tweets…
        </p>
      )
    }
    return (
      <div className="flex flex-col items-start gap-3 p-4">
        <p role="alert">{formatApiError(error)}</p>
        <button type="button" onClick={() => void refetch()} className={button}>
          Reintentar
        </button>
      </div>
    )
  }

  if (data.length === 0 && !hasNextPage) return <p className="p-4 text-neutral-600">{emptyMessage}</p>

  return (
    <>
      <ul className="divide-y divide-neutral-200">
        {data.map((tweet) => (
          <li key={tweet.id}>
            <TweetCard tweet={tweet} />
          </li>
        ))}
      </ul>
      {hasNextPage && (
        <div className="flex flex-col items-center gap-3 border-t border-neutral-200 p-4">
          {isFetchNextPageError && <p role="alert">{formatApiError(error)}</p>}
          <button
            ref={end}
            type="button"
            disabled={isFetchingNextPage}
            onClick={() => void fetchNextPage()}
            className={button}
          >
            {isFetchingNextPage ? 'Cargando…' : isFetchNextPageError ? 'Reintentar' : 'Cargar más'}
          </button>
        </div>
      )}
    </>
  )
}
