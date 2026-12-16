import { describe, expect, it } from 'vitest'
import { afterSignIn } from './afterSignIn'

describe('afterSignIn', () => {
  it.each(['/', '/u/ada', '/search?q=ada&page=2', '/u/login', '/loginfo'])('goes back to %s', (next) => {
    expect(afterSignIn(next)).toBe(next)
  })

  it.each([null, '', 'https://evil.example', '//evil.example', '/\\evil.example', 'javascript:alert(1)'])(
    'goes home instead of %j',
    (next) => {
      expect(afterSignIn(next)).toBe('/')
    },
  )

  it.each(['/login', '/register', '/login?next=%2Fu%2Fada', '/register#top', '/login/', '/LOGIN', '/u/../login'])(
    'goes home instead of back to the form: %s',
    (next) => {
      expect(afterSignIn(next)).toBe('/')
    },
  )
})
