import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import type { Role, UserSummary } from '../api/types'
import { makeUser } from '../test/factories'
import { AuthContext, AuthContextValue, AuthStatus } from './AuthContext'
import { RoleRoute } from './ProtectedRoute'

function renderAt(path: string, user: UserSummary | null, status: AuthStatus = user ? 'authenticated' : 'anonymous', roles: Role[] = ['ADMIN']) {
  const value: AuthContextValue = {
    user, status,
    login: async () => { throw new Error('non utilisé') },
    logout: async () => undefined,
    updateUser: () => undefined,
  }
  return render(
    <AuthContext.Provider value={value}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/login" element={<p>Page de connexion</p>} />
          <Route path="/employee" element={<p>Accueil employé</p>} />
          <Route path="/admin" element={<p>Accueil admin</p>} />
          <Route element={<RoleRoute roles={roles} />}>
            <Route path="/admin/secret" element={<p>Contenu réservé</p>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

describe('RoleRoute', () => {
  it('shows a spinner while the session is being restored', () => {
    renderAt('/admin/secret', null, 'loading')
    expect(screen.getByTestId('page-spinner')).toBeInTheDocument()
  })

  it('redirects anonymous visitors to the login page', () => {
    renderAt('/admin/secret', null)
    expect(screen.getByText('Page de connexion')).toBeInTheDocument()
  })

  it("redirects a user with the wrong role to their own home", () => {
    renderAt('/admin/secret', makeUser({ role: 'EMPLOYEE' }))
    expect(screen.getByText('Accueil employé')).toBeInTheDocument()
    expect(screen.queryByText('Contenu réservé')).not.toBeInTheDocument()
  })

  it('renders the page for an allowed role', () => {
    renderAt('/admin/secret', makeUser({ id: 1, role: 'ADMIN' }))
    expect(screen.getByText('Contenu réservé')).toBeInTheDocument()
  })
})
