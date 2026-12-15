import { describe, expect, it } from 'vitest'
import { safeNext } from './safeNext'

describe('safeNext', () => {
  it.each(['/home', '/', '/u/ada', '/u/ada?tab=likes#top', '/search?q=%2F%2Fevil'])(
    'keeps the internal path %s',
    (path) => {
      expect(safeNext(path)).toBe(path)
    },
  )

  it.each([
    ['protocol-relative URL', '//evil.example'],
    ['absolute URL', 'https://evil.example'],
    ['backslash, which browsers read as a slash', '/\\evil.example'],
    ['tab, which browsers strip so it becomes //', '/\t/evil.example'],
    ['newline, which browsers strip so it becomes //', '/\n/evil.example'],
    ['javascript: URL', 'javascript:alert(1)'],
    ['relative path', 'home'],
    ['leading space', ' /home'],
    ['empty string', ''],
  ])('falls back to / for a %s', (_case, path) => {
    expect(safeNext(path)).toBe('/')
  })

  it('falls back to / when there is no next', () => {
    expect(safeNext(null)).toBe('/')
    expect(safeNext(undefined)).toBe('/')
  })
})
