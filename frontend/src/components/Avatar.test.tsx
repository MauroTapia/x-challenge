import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Avatar, colorFor, initials } from './Avatar'

describe('initials', () => {
  it.each([
    ['Mauro Tapia', 'mauro', 'MT'],
    ['  ana  maría  lópez ', 'ana', 'AM'],
    ['Cher', 'cher', 'C'],
    ['   ', 'zeta', 'Z'],
  ])('%j / %s → %s', (displayName, username, expected) => {
    expect(initials(displayName, username)).toBe(expected)
  })
})

describe('colorFor', () => {
  it('is stable for the same username', () => {
    expect(colorFor('mauro')).toBe(colorFor('mauro'))
  })

  it('returns a palette class', () => {
    expect(colorFor('someone')).toMatch(/^bg-\w+-600$/)
  })
})

describe('Avatar', () => {
  it('renders the initials and is hidden from assistive tech', () => {
    render(<Avatar displayName="Mauro Tapia" username="mauro" />)

    const avatar = screen.getByText('MT')
    expect(avatar).toHaveAttribute('aria-hidden', 'true')
  })
})
