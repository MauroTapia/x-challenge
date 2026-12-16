import type { FieldErrors } from '../components/form/useForm'
import { FIELD_RULES, LOGIN_RULES, type AuthField } from './fieldRules'

export type RegisterValues = Record<AuthField, string>

/**
 * The limits of `RegisterRequest` in the contract (data-model.md, Registration), checked before sending (007, Q12). The
 * server has the last word. Email and display name are trimmed as it does; a username or a password is not.
 */
const REGISTER_CHECKS: Record<AuthField, (value: string) => boolean> = {
  email: (value) => /^[^\s@]+@[^\s@]+$/.test(value.trim()) && value.trim().length <= 254,
  username: (value) => /^[A-Za-z0-9_]{3,15}$/.test(value),
  displayName: (value) => value.trim().length >= 1 && value.trim().length <= 50,
  // BCrypt only reads 72 bytes, and a character can take up to 4 (001, Q6)
  password: (value) => value.length >= 8 && new TextEncoder().encode(value).length <= 72,
}

export function validateRegister(values: RegisterValues): FieldErrors<RegisterValues> {
  const errors: FieldErrors<RegisterValues> = {}
  for (const field of Object.keys(REGISTER_CHECKS) as AuthField[]) {
    if (!REGISTER_CHECKS[field](values[field])) errors[field] = FIELD_RULES[field]
  }
  return errors
}

export type LoginValues = { email: string; password: string }

export function validateLogin({ email, password }: LoginValues): FieldErrors<LoginValues> {
  return {
    ...(email.trim() === '' && { email: LOGIN_RULES.email }),
    ...(password === '' && { password: LOGIN_RULES.password }),
  }
}
