import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { formatApiError } from '../api/formatApiError'
import { useDeleteTweet, useLikeTweet, withLike } from '../api/tweets'
import type { Tweet } from '../api/types'
import { loginPath } from '../auth/loginPath'
import { useAuth } from '../auth/useAuth'
import { Avatar } from './Avatar'
import { fullTime, tweetTime } from './tweetTime'

const action =
  'inline-flex min-h-11 items-center gap-1 rounded-full px-3 text-sm hover:bg-neutral-100 focus-visible:outline-2 focus-visible:outline-sky-700'

/** A tweet, with what the viewer can do with it: like it, and delete it if it is theirs. */
export function TweetCard({ tweet }: { tweet: Tweet }) {
  const { user } = useAuth()
  const { author, content, createdAt } = tweet
  return (
    <article className="flex gap-3 px-4 pt-3 pb-1">
      <Avatar displayName={author.displayName} username={author.username} />
      <div className="min-w-0 flex-1">
        <p className="flex items-baseline gap-2 text-sm">
          <Link
            to={`/u/${author.username}`}
            className="flex min-w-0 gap-1 hover:underline focus-visible:outline-2 focus-visible:outline-sky-700"
          >
            <span className="truncate font-semibold">{author.displayName}</span>{' '}
            <span className="max-w-[60%] shrink-0 truncate text-neutral-600">@{author.username}</span>
          </Link>
          <time dateTime={createdAt} title={fullTime(createdAt)} className="shrink-0 text-neutral-600">
            {tweetTime(createdAt)}
          </time>
        </p>
        <p className="wrap-anywhere whitespace-pre-wrap">{content}</p>
        <div className="-ml-3 flex flex-wrap items-center gap-x-2">
          {user ? <LikeButton tweet={tweet} /> : <LikesForVisitors count={tweet.likeCount} />}
          {user?.id === author.id && <DeleteButton id={tweet.id} />}
        </div>
      </div>
    </article>
  )
}

function LikeButton({ tweet }: { tweet: Tweet }) {
  const like = useLikeTweet()
  // Shown as liked while the server answers; if it fails, the tweet is still as it was.
  const { likedByMe, likeCount } = like.isPending ? withLike(tweet, like.variables.liked) : tweet
  return (
    <>
      <button
        type="button"
        aria-pressed={likedByMe}
        aria-label={`Me gusta: ${likeCount}`}
        aria-busy={like.isPending}
        onClick={() => {
          if (!like.isPending) like.mutate({ id: tweet.id, liked: !tweet.likedByMe }) // not `disabled`: it loses the focus
        }}
        className={`${action} ${likedByMe ? 'font-semibold text-rose-700' : 'text-neutral-600'}`}
      >
        <Heart filled={likedByMe} />
        {likeCount}
      </button>
      <Failure error={like.error} />
    </>
  )
}

function LikesForVisitors({ count }: { count: number }) {
  const location = useLocation()
  return (
    <Link to={loginPath(location)} className={`${action} text-neutral-600`}>
      <Heart filled={false} />
      {count}
      <span className="sr-only"> me gusta. Iniciá sesión para sumar el tuyo</span>
    </Link>
  )
}

/** Deleting cannot be undone, so it asks first, in place. The focus follows the question and comes back. */
function DeleteButton({ id }: { id: string }) {
  const remove = useDeleteTweet()
  const [step, setStep] = useState<'idle' | 'asking' | 'cancelled'>('idle')

  if (step !== 'asking') {
    return (
      <button
        type="button"
        autoFocus={step === 'cancelled'}
        onClick={() => setStep('asking')}
        className={`${action} text-neutral-600`}
      >
        Borrar
      </button>
    )
  }
  return (
    <div role="group" aria-label="¿Borrar este tweet?" className="flex flex-wrap items-center">
      <button
        type="button"
        disabled={remove.isPending}
        onClick={() => remove.mutate(id)}
        className={`${action} font-semibold text-red-700 disabled:opacity-60`}
      >
        {remove.isPending ? 'Borrando…' : 'Sí, borrar'}
      </button>
      <button
        type="button"
        autoFocus
        disabled={remove.isPending}
        onClick={() => setStep('cancelled')}
        className={`${action} disabled:opacity-60`}
      >
        Cancelar
      </button>
      <Failure error={remove.error} />
    </div>
  )
}

function Failure({ error }: { error: unknown }) {
  if (!error) return null
  return (
    <p role="alert" className="w-full pb-2 pl-3 text-sm text-red-700">
      {formatApiError(error)}
    </p>
  )
}

function Heart({ filled }: { filled: boolean }) {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 24 24"
      className="h-5 w-5"
      fill={filled ? 'currentColor' : 'none'}
      stroke="currentColor"
      strokeWidth="2"
      strokeLinejoin="round"
    >
      <path d="M12 20.5 4.2 12.9a5 5 0 0 1 7.1-7.1l.7.7.7-.7a5 5 0 0 1 7.1 7.1Z" />
    </svg>
  )
}
