/** What each field accepts, in words. Used for our own checks and for what the server says about the same field. */
export const FIELD_RULES = {
  email: 'Escribí un email válido, como nombre@ejemplo.com',
  username: 'De 3 a 15 letras, números o guiones bajos, sin espacios',
  displayName: 'Escribí tu nombre, de hasta 50 caracteres',
  password: 'Al menos 8 caracteres; si es muy larga, acortala',
} as const

export type AuthField = keyof typeof FIELD_RULES
