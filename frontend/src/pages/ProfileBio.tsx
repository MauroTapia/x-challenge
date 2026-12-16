import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { formatApiError } from '../api/formatApiError'
import { useUpdateBio } from '../api/users'
import { primaryButton, secondaryButton } from '../components/buttonStyles'

const MAX_LENGTH = 160

/** As the server counts: trimmed, in code points, so an emoji is one. */
const lengthOf = (bio: string) => [...bio.trim()].length

export function ProfileBio({ bio, editable }: { bio: string; editable: boolean }) {
  const [editing, setEditing] = useState(false)
  const editButton = useRef<HTMLButtonElement>(null)
  const wasEditing = useRef(false)

  useEffect(() => {
    if (wasEditing.current && !editing) editButton.current?.focus()
    wasEditing.current = editing
  }, [editing])

  if (editing) return <BioForm bio={bio} close={() => setEditing(false)} />
  return (
    <>
      {bio && <p className="break-words whitespace-pre-wrap">{bio}</p>}
      {editable && (
        <button ref={editButton} type="button" onClick={() => setEditing(true)} className={secondaryButton}>
          Editar bio
        </button>
      )}
    </>
  )
}

function BioForm({ bio, close }: { bio: string; close: () => void }) {
  const [text, setText] = useState(bio)
  const [rejected, setRejected] = useState(false)
  const update = useUpdateBio()
  const id = useId()
  const field = useRef<HTMLTextAreaElement>(null)
  const length = lengthOf(text)
  const tooLong = length > MAX_LENGTH
  const error =
    rejected && tooLong
      ? `La bio puede tener hasta ${MAX_LENGTH} caracteres.`
      : update.isError
        ? formatApiError(update.error)
        : null

  useEffect(() => field.current?.focus(), [])

  function save(event: FormEvent) {
    event.preventDefault()
    if (update.isPending) return
    setRejected(tooLong)
    if (tooLong) field.current?.focus()
    else update.mutate(text.trim(), { onSuccess: close })
  }

  return (
    <form onSubmit={save} className="space-y-2">
      <label htmlFor={id} className="block text-sm font-semibold">
        Bio
      </label>
      <textarea
        ref={field}
        id={id}
        rows={3}
        value={text}
        onChange={(event) => setText(event.target.value)}
        aria-invalid={tooLong || undefined}
        aria-describedby={`${id}-count`}
        className="w-full rounded-lg border border-neutral-500 bg-white px-3 py-2 outline-none focus:ring-2 focus:ring-sky-700"
      />
      {error && (
        <p role="alert" className="text-sm break-words text-red-700">
          {error}
        </p>
      )}
      <div className="flex flex-wrap items-center gap-2">
        <span id={`${id}-count`} className={`mr-auto text-sm ${tooLong ? 'text-red-700' : 'text-neutral-600'}`}>
          {`${length}/${MAX_LENGTH}`}
        </span>
        <button type="button" onClick={close} className={secondaryButton}>
          Cancelar
        </button>
        <button type="submit" aria-disabled={update.isPending} className={primaryButton}>
          {update.isPending ? 'Guardando…' : 'Guardar'}
        </button>
      </div>
    </form>
  )
}
