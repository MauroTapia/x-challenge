import { useEffect, useRef, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useUserSearch } from '../api/users'
import { UserList } from '../components/UserList'
import { useDocumentTitle } from '../components/useDocumentTitle'

/** The server's limit, in code points: an emoji counts as one. */
const MAX_LENGTH = 50

/** The search is in the address (`?q=`), so it can be shared and survives going back, reloading and signing in. */
export function SearchPage() {
  useDocumentTitle('Buscar')
  const [params, setParams] = useSearchParams()
  const text = (params.get('q') ?? '').trim()
  const tooLong = [...text].length > MAX_LENGTH
  const query = useUserSearch(text, { enabled: !tooLong })
  const input = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (input.current) input.current.value = text
  }, [text])

  function search(event: FormEvent) {
    event.preventDefault()
    const wanted = input.current!.value.trim()
    if (wanted !== text) setParams(wanted ? { q: wanted } : {})
  }

  return (
    <section>
      <div className="space-y-3 border-b border-neutral-200 p-4">
        <h1 className="text-xl font-bold">Buscar</h1>
        <form role="search" onSubmit={search}>
          {/* Enter sends it; on a phone, the search key of the keyboard */}
          <input
            ref={input}
            type="search"
            name="q"
            aria-label="Buscar usuarios"
            placeholder="Nombre o usuario"
            defaultValue={text}
            enterKeyHint="search"
            autoCapitalize="none"
            autoComplete="off"
            className="w-full rounded-full border border-neutral-500 bg-white px-4 py-2 outline-none focus:ring-2 focus:ring-sky-700"
          />
        </form>
      </div>
      {tooLong ? (
        <p role="alert" className="p-4 text-red-700">
          Hasta {MAX_LENGTH} caracteres.
        </p>
      ) : text === '' ? (
        <p className="p-4 text-neutral-600">Escribí un nombre o un usuario y presioná Enter.</p>
      ) : (
        <UserList label="Resultados" query={query} empty={`No encontramos a nadie con “${text}”.`} />
      )}
    </section>
  )
}
