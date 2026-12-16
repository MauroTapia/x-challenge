import { act, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { TextField } from './TextField'
import { useForm, type Failure } from './useForm'

type Values = { email: string; name: string }

describe('useForm (007, Q6, Q11)', () => {
  const send = vi.fn<(values: Values) => Promise<void>>()
  const explain = vi.fn<(error: unknown) => Failure<Values>>()

  beforeEach(() => {
    send.mockReset().mockResolvedValue(undefined)
    explain.mockReset().mockReturnValue({})
  })

  function Form() {
    const form = useForm<Values>({
      initial: { email: '', name: '' },
      validate: ({ email, name }) => ({
        email: email.includes('@') ? undefined : 'Email inválido',
        name: name ? undefined : 'Falta el nombre',
      }),
      send,
      explain,
    })
    return (
      <form {...form.props}>
        {form.error && <p role="alert">{form.error}</p>}
        <TextField label="Email" {...form.field('email')} />
        <TextField label="Nombre" {...form.field('name')} />
        <button disabled={form.sending}>{form.sending ? 'Enviando…' : 'Enviar'}</button>
      </form>
    )
  }

  const email = () => screen.getByLabelText('Email')
  const name = () => screen.getByLabelText('Nombre')
  const submit = () => userEvent.click(screen.getByRole('button'))

  it('says nothing while the form is filled in for the first time', async () => {
    render(<Form />)

    await userEvent.type(email(), 'ada')
    await userEvent.tab()

    expect(email()).toBeValid()
  })

  it('sends nothing if a field is wrong: shows every error and goes to the first', async () => {
    render(<Form />)

    await submit()

    expect(send).not.toHaveBeenCalled()
    expect(email()).toHaveAccessibleDescription('Email inválido')
    expect(name()).toHaveAccessibleDescription('Falta el nombre')
    expect(email()).toHaveFocus()
  })

  it('goes to the first field in error, not to the first field', async () => {
    render(<Form />)
    await userEvent.type(email(), 'ada@example.com')

    await submit()

    expect(name()).toHaveFocus()
  })

  it('after a failed submit, checks the fields that were wrong as they change, and only those', async () => {
    render(<Form />)
    await userEvent.type(name(), 'Ada')
    await submit()

    await userEvent.type(email(), 'ada@')
    expect(email()).toBeValid()
    await userEvent.clear(email())
    expect(email()).toHaveAccessibleDescription('Email inválido') // wrong again: it says so at once

    await userEvent.clear(name())
    expect(name()).toBeValid() // it was right when sent: wait for the next submit
  })

  async function fillIn() {
    await userEvent.type(email(), 'ada@example.com')
    await userEvent.type(name(), 'Ada')
  }

  it('sends the values, once, and cannot be sent again meanwhile', async () => {
    let finish!: () => void
    send.mockReturnValue(new Promise<void>((resolve) => (finish = resolve)))
    render(<Form />)
    await fillIn()

    await submit()
    expect(screen.getByRole('button', { name: 'Enviando…' })).toBeDisabled()
    await userEvent.type(name(), '{Enter}') // does not go through the button

    expect(send).toHaveBeenCalledExactlyOnceWith({ email: 'ada@example.com', name: 'Ada' })
    await act(async () => finish())
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeEnabled()
  })

  it('sends once even if it is submitted twice before it is drawn again', async () => {
    send.mockReturnValue(new Promise(() => {}))
    render(<Form />)
    await fillIn()

    const form = screen.getByRole('button').closest('form')!
    act(() => {
      form.requestSubmit()
      form.requestSubmit()
    })

    expect(send).toHaveBeenCalledOnce()
  })

  it('keeps every field when a password manager fills them in at the same time', () => {
    render(<Form />)

    act(() => {
      fireEvent.change(email(), { target: { value: 'ada@example.com' } })
      fireEvent.change(name(), { target: { value: 'Ada' } })
    })

    expect(email()).toHaveValue('ada@example.com')
    expect(name()).toHaveValue('Ada')
  })

  it('shows what the server says about the fields, keeps the values, and forgets it when they change', async () => {
    send.mockRejectedValue(new Error('409'))
    explain.mockReturnValue({ fields: { name: 'Ya está en uso' } })
    render(<Form />)
    await fillIn()

    await submit()

    expect(name()).toHaveAccessibleDescription('Ya está en uso')
    expect(name()).toHaveFocus()
    expect(name()).toHaveValue('Ada')
    expect(email()).toHaveValue('ada@example.com')
    await userEvent.type(name(), 'x')
    expect(name()).toBeValid()
  })

  it('shows an error of the whole form, and can empty a field and go to it', async () => {
    send.mockRejectedValue(new Error('401'))
    explain.mockReturnValue({ form: 'No coincide', empty: 'name' })
    render(<Form />)
    await fillIn()

    await submit()

    expect(screen.getByRole('alert')).toHaveTextContent('No coincide')
    expect(name()).toHaveValue('')
    expect(name()).toHaveFocus()
    expect(email()).toHaveValue('ada@example.com')
  })

  it('takes away the error of the whole form when it is sent again', async () => {
    send.mockRejectedValueOnce(new Error('503')).mockReturnValue(new Promise(() => {}))
    explain.mockReturnValue({ form: 'Algo salió mal' })
    render(<Form />)
    await fillIn()
    await submit()
    expect(screen.getByRole('alert')).toBeInTheDocument()

    await submit()

    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})
