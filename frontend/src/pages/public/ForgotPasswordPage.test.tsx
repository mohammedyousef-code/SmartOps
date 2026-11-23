import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import ForgotPasswordPage from './ForgotPasswordPage'

const requestPasswordReset = vi.fn()
vi.mock('../../api/auth', () => ({ authApi: { requestPasswordReset: (...args: unknown[]) => requestPasswordReset(...args) } }))

describe('ForgotPasswordPage', () => {
  it('validates the email first', async () => {
    render(<MemoryRouter><ForgotPasswordPage /></MemoryRouter>)
    await userEvent.click(screen.getByRole('button', { name: 'Envoyer le lien' }))
    expect(await screen.findByText("L'email est obligatoire")).toBeInTheDocument()
    expect(requestPasswordReset).not.toHaveBeenCalled()
  })

  it('shows a neutral confirmation that does not reveal whether the account exists', async () => {
    requestPasswordReset.mockResolvedValue(undefined)
    render(<MemoryRouter><ForgotPasswordPage /></MemoryRouter>)
    await userEvent.type(screen.getByLabelText('Adresse email'), 'quelquun@smartops.local')
    await userEvent.click(screen.getByRole('button', { name: 'Envoyer le lien' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Si un compte correspond à cette adresse')
    expect(requestPasswordReset).toHaveBeenCalledWith('quelquun@smartops.local')
  })
})
