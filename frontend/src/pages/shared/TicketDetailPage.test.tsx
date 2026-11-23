import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Ticket, UserSummary } from '../../api/types'
import { AuthContext, AuthContextValue } from '../../auth/AuthContext'
import { ToastProvider } from '../../components/Toast'
import { makeTicket, makeUser } from '../../test/factories'
import TicketDetailPage from './TicketDetailPage'

let currentTicket: Ticket

vi.mock('../../api/tickets', async (importOriginal) => {
  const original = await importOriginal<typeof import('../../api/tickets')>()
  return {
    ...original,
    ticketsApi: {
      ...original.ticketsApi,
      get: vi.fn(async () => currentTicket),
      history: vi.fn(async () => []),
      comments: vi.fn(async () => []),
      attachments: vi.fn(async () => []),
    },
  }
})
vi.mock('../../api/interventions', () => ({
  interventionsApi: { list: vi.fn(async () => ({ content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 })) },
}))
vi.mock('../../api/users', async (importOriginal) => {
  const original = await importOriginal<typeof import('../../api/users')>()
  return { ...original, techniciansApi: { ...original.techniciansApi, list: vi.fn(async () => []) } }
})

function renderPage(user: UserSummary) {
  const value: AuthContextValue = { user, status: 'authenticated', login: vi.fn(), logout: async () => undefined, updateUser: () => undefined }
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <AuthContext.Provider value={value}>
          <MemoryRouter initialEntries={['/tickets/1']}>
            <Routes><Route path="/tickets/:id" element={<TicketDetailPage />} /></Routes>
          </MemoryRouter>
        </AuthContext.Provider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

const button = (name: string) => screen.queryByRole('button', { name })

describe('TicketDetailPage — actions selon le rôle', () => {
  beforeEach(() => {
    currentTicket = makeTicket()
  })

  it('shows the ticket header, description and SLA information', async () => {
    renderPage(makeUser({ id: 10, role: 'EMPLOYEE' }))
    expect(await screen.findByRole('heading', { name: /TCK-2026-000001 — Wi-Fi inaccessible/ })).toBeInTheDocument()
    expect(screen.getByText('Plus de connexion')).toBeInTheDocument()
    expect(screen.getByText('Non assigné')).toBeInTheDocument()
  })

  it('lets the admin assign, reclassify or cancel an open ticket', async () => {
    renderPage(makeUser({ id: 1, role: 'ADMIN', email: 'admin@smartops.local' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(button('Assigner')).toBeInTheDocument()
    expect(button('Modifier la classification')).toBeInTheDocument()
    expect(button('Annuler le ticket')).toBeInTheDocument()
    expect(button('Accepter')).not.toBeInTheDocument()
  })

  it('lets the assigned technician accept or refuse, but not assign', async () => {
    currentTicket = makeTicket({ status: 'ASSIGNED', assignedTo: 20 })
    renderPage(makeUser({ id: 20, role: 'TECHNICIAN', email: 'tech@smartops.local' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(button('Accepter')).toBeInTheDocument()
    expect(button('Refuser')).toBeInTheDocument()
    expect(button('Assigner')).not.toBeInTheDocument()
    expect(button('Nouvelle intervention')).toBeInTheDocument()
    expect(screen.getByText('Vous')).toBeInTheDocument()
  })

  it('asks the creator to confirm or reopen a resolved ticket', async () => {
    currentTicket = makeTicket({ status: 'RESOLVED', assignedTo: 20, resolutionDetails: 'Borne remplacée' })
    renderPage(makeUser({ id: 10, role: 'EMPLOYEE' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(button('Confirmer la résolution')).toBeInTheDocument()
    expect(button('Rouvrir')).toBeInTheDocument()
    expect(screen.getByText('Borne remplacée')).toBeInTheDocument()
  })

  it('hides interventions from employees and every action from a manager', async () => {
    currentTicket = makeTicket({ status: 'IN_PROGRESS', assignedTo: 20 })
    renderPage(makeUser({ id: 3, role: 'MANAGER', email: 'manager@smartops.local' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(button('Marquer comme résolu')).not.toBeInTheDocument()
    expect(button('Assigner')).not.toBeInTheDocument()
    expect(button('Réassigner')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Nouveau commentaire')).not.toBeInTheDocument()
  })
})
