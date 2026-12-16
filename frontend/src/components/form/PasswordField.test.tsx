import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { PasswordField } from './PasswordField'

describe('PasswordField (007, Q19)', () => {
  function renderInForm(error?: string) {
    const onSubmit = vi.fn((event: React.FormEvent) => event.preventDefault())
    render(
      <form onSubmit={onSubmit}>
        <PasswordField
          label="Contraseña"
          name="password"
          autoComplete="current-password"
          value="secreta"
          onChange={() => {}}
          error={error}
        />
      </form>,
    )
    return { onSubmit, input: screen.getByLabelText('Contraseña'), toggle: screen.getByRole('button') }
  }

  it('hides the password until asked, and says which way it is', async () => {
    const { input, toggle } = renderInForm()
    expect(input).toHaveAttribute('type', 'password')
    expect(input).toHaveAttribute('autocomplete', 'current-password')
    expect(toggle).toHaveAccessibleName('Mostrar contraseña')
    expect(toggle).toHaveAttribute('aria-pressed', 'false')

    await userEvent.click(toggle)

    expect(input).toHaveAttribute('type', 'text')
    expect(input).toHaveValue('secreta')
    expect(toggle).toHaveAccessibleName('Mostrar contraseña') // the name stays; aria-pressed is what changes
    expect(toggle).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(toggle)
    expect(input).toHaveAttribute('type', 'password')
  })

  it('does not send the form when it is toggled, with the mouse or the keyboard', async () => {
    const { onSubmit, toggle } = renderInForm()

    expect(toggle).toHaveAttribute('type', 'button')
    await userEvent.click(toggle)
    await userEvent.keyboard('{Enter}')

    expect(onSubmit).not.toHaveBeenCalled()
  })

  it('ties its error to the input', () => {
    expect(renderInForm('Escribí tu contraseña').input).toHaveAccessibleDescription('Escribí tu contraseña')
  })
})
