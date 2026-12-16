import { formatApiError } from '../api/formatApiError'
import { secondaryButton } from './buttonStyles'

/** Something could not be loaded: why, and a way to try again. */
export function LoadError({ error, retry }: { error: unknown; retry: () => void }) {
  return (
    <div className="space-y-3 p-4">
      <p role="alert" className="text-sm break-words text-red-700">
        {formatApiError(error)}
      </p>
      <button type="button" onClick={retry} className={secondaryButton}>
        Reintentar
      </button>
    </div>
  )
}
