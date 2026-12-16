import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { createTweetServer } from '../test/handlers/tweets'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { Compose } from './Compose'

describe('Compose', () => {
  function show() {
    const backend = createTweetServer()
    server.use(...backend.handlers)
    renderWithProviders(<Compose />)
    return backend
  }

  const box = () => screen.getByRole('textbox', { name: '¿Qué está pasando?' })
  const submit = () => screen.getByRole('button', { name: 'Publicar' })
  const write = (value: string) => fireEvent.change(box(), { target: { value } })

  it('publishes the tweet and leaves the box ready for another', async () => {
    const backend = show()

    await userEvent.type(box(), 'hello')
    await userEvent.click(submit())

    await waitFor(() => expect(box()).toHaveValue(''))
    expect(backend.callsTo('create')).toEqual(['hello'])
    expect(screen.getByText('Tweet publicado')).toBeInTheDocument()
  })

  it('counts 280 emoji as 280, and publishes them', async () => {
    const backend = show()

    write('😀'.repeat(280))
    expect(screen.getByText('280/280')).toBeInTheDocument()
    await userEvent.click(submit())

    await waitFor(() => expect(box()).toHaveValue(''))
    expect(backend.state.tweets[0]?.content).toBe('😀'.repeat(280))
  })

  it('does not count the spaces around', () => {
    show()

    write(`  ${'a'.repeat(280)} \n`)

    expect(screen.getByText('280/280')).toBeInTheDocument()
    expect(submit()).toBeEnabled()
  })

  it('does not publish more than 280, and says by how much', () => {
    show()

    write('😀'.repeat(282))

    expect(screen.getByText('282/280')).toBeInTheDocument()
    expect(box()).toHaveAccessibleDescription(/Te pasaste por 2 caracteres/)
    expect(box()).toHaveAttribute('aria-invalid', 'true')
    expect(submit()).toBeDisabled()
  })

  it('does not publish a blank tweet', () => {
    show()
    expect(submit()).toBeDisabled()

    write(' \n ')

    expect(screen.getByText('0/280')).toBeInTheDocument()
    expect(submit()).toBeDisabled()
  })

  it('keeps the text, and says what happened, when it fails; it is never sent again on its own', async () => {
    const backend = show()
    backend.failNext('create', 503)

    await userEvent.type(box(), 'hello')
    await userEvent.click(submit())

    expect(await screen.findByRole('alert')).toHaveTextContent('req-create')
    expect(box()).toHaveValue('hello')
    expect(backend.callsTo('create')).toHaveLength(1)
  })

  it('cannot be sent twice while it is being published', async () => {
    const backend = show()
    const release = backend.hold('create')

    await userEvent.type(box(), 'hello')
    await userEvent.click(submit())

    expect(await screen.findByRole('button', { name: 'Publicando…' })).toBeDisabled()
    expect(box()).toHaveAttribute('readonly')
    release()
    await waitFor(() => expect(box()).toHaveValue(''))
    expect(backend.callsTo('create')).toHaveLength(1)
  })
})
