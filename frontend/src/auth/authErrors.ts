import { ApiError } from '../api/errors'
import { formatApiError } from '../api/formatApiError'
import { AuthTimeoutError } from '../api/session/authTimeout'
import type { FieldErrors, Failure } from '../components/form/useForm'
import { FIELD_RULES, type AuthField } from './fieldRules'

/**
 * What the forms show when the server says no (007, Q7; data-model.md "Messages by status and field"). The status and the
 * name of the field decide, never the words of the server: those are for developers, in English, and may change.
 * Anything not foreseen goes to `formatApiError`, with its request id.
 */

type LoginValues = { email: string; password: string }
type RegisterValues = Record<AuthField, string>

const TAKEN: FieldErrors<RegisterValues> = {
  email: 'Ese email ya está en uso',
  username: 'Ese usuario ya está en uso',
}

export interface RegisterFailure extends Failure<RegisterValues> {
  /** The account may exist: offer to sign in. */
  maybeCreated?: boolean
}

export function explainLoginError(error: unknown): Failure<LoginValues> {
  if (error instanceof ApiError && error.status === 401) {
    return { form: 'Email o contraseña incorrectos', empty: 'password' } // does not say which one (001, Q5)
  }
  return rejectedFields<LoginValues>(error, 400, { email: FIELD_RULES.email, password: FIELD_RULES.password })
}

export function explainRegisterError(error: unknown): RegisterFailure {
  if (error instanceof AuthTimeoutError && error.sent) {
    return { form: 'No sabemos si se creó tu cuenta. Probá iniciar sesión.', maybeCreated: true } // 007, Q23
  }
  const conflict = error instanceof ApiError && error.status === 409
  return conflict
    ? rejectedFields<RegisterValues>(error, 409, TAKEN)
    : rejectedFields<RegisterValues>(error, 400, FIELD_RULES)
}

/** The message of each field that the server rejected with `status`, or the last resort if it named none we know. */
function rejectedFields<V>(error: unknown, status: number, messages: FieldErrors<V>): Failure<V> {
  const fields: FieldErrors<V> = {}
  if (error instanceof ApiError && error.status === status) {
    for (const { field } of error.problem?.errors ?? []) {
      const name = field as keyof V
      if (Object.hasOwn(messages, field)) fields[name] = messages[name]
    }
  }
  return Object.keys(fields).length > 0 ? { fields } : { form: formatApiError(error) }
}
