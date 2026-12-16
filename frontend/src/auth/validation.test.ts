import { describe, expect, it } from 'vitest'
import { FIELD_RULES } from './fieldRules'
import { validateRegister } from './validation'

const valid = { email: 'ada@example.com', username: 'ada_1', displayName: 'Ada', password: 'correct horse' }

describe('validateRegister (007, Q12): the limits of the contract', () => {
  it('accepts a valid form', () => {
    expect(validateRegister(valid)).toEqual({})
  })

  it.each([
    ['email', 'a@b'],
    ['email', '  ada@example.com '],
    ['email', `${'a'.repeat(242)}@example.com`], // 254
    ['username', 'abc'],
    ['username', 'Ada_Lovelace_15'], // 15
    ['displayName', 'A'],
    ['displayName', ` ${'x'.repeat(50)} `],
    ['displayName', 'Ñandú 🦤'],
    ['password', '12345678'],
    ['password', 'a'.repeat(72)],
    ['password', '€'.repeat(24)], // 72 bytes
    ['password', '        '], // spaces count in a password
  ] as const)('accepts %s at its limit: %j', (field, value) => {
    expect(validateRegister({ ...valid, [field]: value })).toEqual({})
  })

  it.each([
    ['email', ''],
    ['email', 'ada'],
    ['email', 'ada@'],
    ['email', 'ada @example.com'],
    ['email', `${'a'.repeat(243)}@example.com`], // 255
    ['username', 'ab'],
    ['username', 'Ada_Lovelace_016'], // 16
    ['username', 'ada.l'],
    ['username', 'ñandu'],
    ['username', ' ada'],
    ['displayName', '   '],
    ['displayName', 'x'.repeat(51)],
    ['password', '1234567'],
    ['password', 'a'.repeat(73)],
    ['password', '€'.repeat(25)], // 25 characters, 75 bytes
  ] as const)('rejects %s past it: %j', (field, value) => {
    expect(validateRegister({ ...valid, [field]: value })).toEqual({ [field]: FIELD_RULES[field] })
  })
})
