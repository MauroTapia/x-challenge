import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { TextField } from './TextField'

describe('TextField (007, Q6)', () => {
  it('is found by its visible label, and passes on what is typed', async () => {
    const onChange = vi.fn()
    render(<TextField label="Email" name="email" type="email" autoComplete="email" value="" onChange={onChange} />)

    const input = screen.getByLabelText('Email')
    await userEvent.type(input, 'a')

    expect(screen.getByText('Email')).toBeVisible()
    expect(input).toHaveAttribute('type', 'email')
    expect(input).toHaveAttribute('autocomplete', 'email')
    expect(onChange).toHaveBeenCalledWith('a')
  })

  it('is valid and has no description without an error', () => {
    render(<TextField label="Email" name="email" value="" onChange={() => {}} />)

    expect(screen.getByLabelText('Email')).not.toBeInvalid()
    expect(screen.getByLabelText('Email')).not.toHaveAttribute('aria-describedby')
  })

  it('ties the error, and the hint if there is one, to the input', () => {
    render(
      <TextField label="Usuario" name="username" value="a" onChange={() => {}} hint="De 3 a 15" error="Muy corto" />,
    )

    expect(screen.getByLabelText('Usuario')).toBeInvalid()
    expect(screen.getByLabelText('Usuario')).toHaveAccessibleDescription('Muy corto De 3 a 15')
  })

  it('does not say the same thing twice when the error starts with the hint', () => {
    render(
      <TextField
        label="Usuario"
        name="username"
        value="a"
        onChange={() => {}}
        hint="De 3 a 15"
        error="De 3 a 15 letras"
      />,
    )

    expect(screen.getByLabelText('Usuario')).toHaveAccessibleDescription('De 3 a 15 letras')
  })

  it('keeps two fields with the same name apart', () => {
    render(
      <>
        <TextField label="Uno" name="email" value="" onChange={() => {}} error="primero" />
        <TextField label="Dos" name="email" value="" onChange={() => {}} error="segundo" />
      </>,
    )

    expect(screen.getByLabelText('Uno')).toHaveAccessibleDescription('primero')
    expect(screen.getByLabelText('Dos')).toHaveAccessibleDescription('segundo')
  })
})
