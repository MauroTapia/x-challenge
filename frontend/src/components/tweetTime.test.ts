import { describe, expect, it } from 'vitest'
import { tweetTime } from './tweetTime'

describe('tweetTime', () => {
  const now = new Date(2026, 11, 16, 12, 0, 0)
  const at = (...date: [number, number, number, number, number, number]) => new Date(...date).toISOString()

  it.each([
    [at(2026, 11, 16, 11, 59, 30), 'ahora'],
    [at(2026, 11, 16, 12, 0, 20), 'ahora'], // the clock of the server may be ahead
    [at(2026, 11, 16, 11, 55, 0), '5 min'],
    [at(2026, 11, 16, 9, 0, 0), '3 h'],
    [at(2026, 11, 14, 12, 0, 0), '14 dic'],
    [at(2025, 11, 14, 12, 0, 0), '14 dic 2025'],
  ])('%s is %s', (createdAt, text) => {
    expect(tweetTime(createdAt, now)).toBe(text)
  })
})
