import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { AxiosError, AxiosResponse } from 'axios'
import { describe, expect, it, vi } from 'vitest'
import type { UserSummary } from '../../api/types'
import { AuthContext, AuthContextValue } from '../../auth/AuthContext'
import { makeUser } from '../../test/factories'
import LoginPage from './LoginPage'

function renderLogin(login: AuthContextValue['login'], user: UserSummary | null = null) {
  const value: AuthContextValue = { user, status: user ? 'authenticated' : 'anonymous', login, logout: async () => undefined, updateUser: () => undefined }
  return render(
    <AuthContext.Provider value={value}>
      <MemoryRouter initialEntries={['/login']}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/admin" element={<p>Tableau de bord admin</p>} />
          <Route path="/employee" element={<p>Accueil employé</p>} />
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

describe('LoginPage', () => {
  it('validates the form before calling the API', async () => {
    const login = vi.fn()
    renderLogin(login)
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))

    expect(await screen.findByText("L'email est obligatoire")).toBeInTheDocument()
    expect(screen.getByText('Le mot de passe est obligatoire')).toBeInTheDocument()
    expect(login).not.toHaveBeenCalled()
  })

  it('rejects a malformed email', async () => {
    const login = vi.fn()
    renderLogin(login)
    await userEvent.type(screen.getByLabelText('Adresse email'), 'pas-un-email')
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'secret')
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))

    expect(await screen.findByText('Email invalide')).toBeInTheDocument()
    expect(login).not.toHaveBeenCalled()
  })

  it('logs in and goes to the home page of the role', async () => {
    const login = vi.fn().mockResolvedValue(makeUser({ role: 'ADMIN' }))
    renderLogin(login)
    await userEvent.type(screen.getByLabelText('Adresse email'), 'admin@smartops.local')
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'UnMotDePasse123')
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))

    await waitFor(() => expect(screen.getByText('Tableau de bord admin')).toBeInTheDocument())
    expect(login).toHaveBeenCalledWith('admin@smartops.local', 'UnMotDePasse123')
  })

  it('shows the server error on invalid credentials', async () => {
    const response = { status: 401, statusText: '', headers: {}, config: {}, data: { detail: 'Identifiants invalides' } } as AxiosResponse
    const login = vi.fn().mockRejectedValue(new AxiosError('401', 'ERR', undefined, undefined, response))
    renderLogin(login)
    await userEvent.type(screen.getByLabelText('Adresse email'), 'admin@smartops.local')
    await userEvent.type(screen.getByLabelText('Mot de passe'), 'mauvais')
    await userEvent.click(screen.getByRole('button', { name: 'Se connecter' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Identifiants invalides')
  })

  it('redirects an already authenticated user away from the login page', () => {
    renderLogin(vi.fn(), makeUser({ role: 'EMPLOYEE' }))
    expect(screen.getByText('Accueil employé')).toBeInTheDocument()
  })

  it('links to the password recovery page', () => {
    renderLogin(vi.fn())
    expect(screen.getByRole('link', { name: 'Mot de passe oublié ?' })).toHaveAttribute('href', '/forgot-password')
  })
})
