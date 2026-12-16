import { useId, useState, type FormEvent } from 'react'
import { formatApiError } from '../api/formatApiError'
import { useCreateTweet } from '../api/tweets'

const MAX_LENGTH = 280

/** Writes a tweet. Counts as the backend does: Unicode code points, without the spaces around (003-tweets, D4, D5). */
export function Compose() {
  const id = useId()
  const [text, setText] = useState('')
  const create = useCreateTweet()

  const length = [...text.trim()].length
  const excess = length - MAX_LENGTH
  const canSend = length > 0 && excess <= 0 && !create.isPending

  function publish(event: FormEvent) {
    event.preventDefault()
    if (canSend) create.mutate(text.trim(), { onSuccess: () => setText('') })
  }

  // No `maxLength` on the box: it counts UTF-16 units, so an emoji would be 2.
  return (
    <form onSubmit={publish} className="space-y-2 border-b border-neutral-200 px-4 py-3">
      <label htmlFor={id} className="sr-only">
        ¿Qué está pasando?
      </label>
      <textarea
        id={id}
        rows={3}
        value={text}
        onChange={(event) => setText(event.target.value)}
        readOnly={create.isPending}
        placeholder="¿Qué está pasando?"
        aria-invalid={excess > 0 ? true : undefined}
        aria-describedby={`${id}-count ${id}-excess`}
        className="block field-sizing-content max-h-80 min-h-20 w-full resize-none rounded-lg border border-neutral-500 px-3 py-2 text-base wrap-anywhere focus-visible:outline-2 focus-visible:outline-sky-700"
      />
      {create.isError && (
        <p role="alert" className="text-sm text-red-700">
          {formatApiError(create.error)}
        </p>
      )}
      <div className="flex items-center justify-end gap-3">
        <p id={`${id}-excess`} aria-live="polite" className="mr-auto text-sm text-red-700">
          {excess > 0 && `Te pasaste por ${excess} ${excess === 1 ? 'carácter' : 'caracteres'}`}
        </p>
        <p
          id={`${id}-count`}
          className={`text-sm tabular-nums ${excess > 0 ? 'font-semibold text-red-700' : 'text-neutral-600'}`}
        >
          {length}/{MAX_LENGTH}
        </p>
        <button
          type="submit"
          disabled={!canSend}
          className="min-h-11 rounded-full bg-sky-700 px-5 font-bold text-white hover:bg-sky-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-sky-700 disabled:opacity-60"
        >
          {create.isPending ? 'Publicando…' : 'Publicar'}
        </button>
      </div>
      <p role="status" className="sr-only">
        {create.isSuccess && text === '' && 'Tweet publicado'}
      </p>
    </form>
  )
}
