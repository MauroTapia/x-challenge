import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/errors'
import { NETWORK_ERROR } from '../api/formatApiError'
import { AuthTimeoutError } from '../api/session/authTimeout'
import { problem } from '../test/authServer'
import { explainLoginError, explainRegisterError } from './authErrors'
import { FIELD_RULES, LOGIN_RULES } from './fieldRules'

const withFields = (status: number, fields: string[], message = 'whatever the server says') =>
  new ApiError(status, { ...problem(status, 'Title', 'req-1'), errors: fields.map((field) => ({ field, message })) })

describe('explainLoginError (007, Q7, Q19)', () => {
  it('does not say which of the two was wrong, and asks for the password again', () => {
    expect(explainLoginError(new ApiError(401, problem(401, 'Unauthorized')))).toEqual({
      form: 'Email o contraseña incorrectos',
      empty: 'password',
    })
  })

  it('puts the rule of the field on a field the server rejects', () => {
    expect(explainLoginError(withFields(400, ['email']))).toEqual({ fields: { email: FIELD_RULES.email } })
  })

  it('does not mention the rules of registration if the server rejects the password', () => {
    expect(explainLoginError(withFields(400, ['password']))).toEqual({ fields: { password: LOGIN_RULES.password } })
  })
})

describe('explainRegisterError (007, Q7, Q23)', () => {
  it.each([
    [['email'], { email: 'Ese email ya está en uso' }],
    [['username'], { username: 'Ese usuario ya está en uso' }],
    [['email', 'username'], { email: 'Ese email ya está en uso', username: 'Ese usuario ya está en uso' }],
  ])('says what is taken: %j', (fields, expected) => {
    expect(explainRegisterError(withFields(409, fields))).toEqual({ fields: expected })
  })

  it('reads the status and the field, never the words of the server', () => {
    expect(explainRegisterError(withFields(409, ['email'], 'must not be blank'))).toEqual(
      explainRegisterError(withFields(409, ['email'], 'already taken')),
    )
  })

  it('puts the rule of the field on every field the server rejects', () => {
    expect(explainRegisterError(withFields(400, ['password', 'displayName']))).toEqual({
      fields: { password: FIELD_RULES.password, displayName: FIELD_RULES.displayName },
    })
  })

  it('says that the account may exist if there was no answer after sending it', () => {
    expect(explainRegisterError(new AuthTimeoutError(true, undefined))).toEqual({
      form: 'No sabemos si se creó tu cuenta. Probá iniciar sesión.',
      maybeCreated: true,
    })
  })

  it('is an ordinary network error if it was never sent: there can be no account', () => {
    expect(explainRegisterError(new AuthTimeoutError(false, undefined))).toEqual({ form: NETWORK_ERROR })
  })
})

describe.each([
  ['login', explainLoginError],
  ['register', explainRegisterError],
])('%s, anything else', (_form, explain) => {
  it.each([
    ['a field the form does not have', withFields(400, ['captcha']), 'Title (id: req-1)'],
    ['a 409 without fields', new ApiError(409, problem(409, 'Conflict', 'req-2')), 'Conflict (id: req-2)'],
    ['a 5xx', new ApiError(503, problem(503, 'Unavailable', 'req-3')), 'Unavailable (id: req-3)'],
    ['no answer', new TypeError('Failed to fetch'), NETWORK_ERROR],
  ])('falls back to formatApiError for %s', (_case, error, form) => {
    expect(explain(error)).toEqual({ form })
  })
})
