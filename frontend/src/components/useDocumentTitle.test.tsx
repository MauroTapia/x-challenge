import { render } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { useDocumentTitle } from './useDocumentTitle'

function Page({ title }: { title: string }) {
  useDocumentTitle(title)
  return null
}

describe('useDocumentTitle (007, Q21)', () => {
  it('names the page and the app, and follows the page', () => {
    const { rerender } = render(<Page title="Buscar" />)
    expect(document.title).toBe('Buscar · x-challenge')

    rerender(<Page title="@ada" />)
    expect(document.title).toBe('@ada · x-challenge')
  })
})
