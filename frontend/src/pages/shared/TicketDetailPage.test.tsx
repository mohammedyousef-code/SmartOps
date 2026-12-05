import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AiSuggestion, Ticket, UserSummary } from '../../api/types'
import { AuthContext, AuthContextValue } from '../../auth/AuthContext'
import { ToastProvider } from '../../components/Toast'
import { makeTicket, makeUser } from '../../test/factories'
import TicketDetailPage from './TicketDetailPage'

let currentTicket: Ticket
let currentSuggestion: AiSuggestion | null = null
const acceptAiSuggestion = vi.fn(async () => currentTicket)
const rejectAiSuggestion = vi.fn(async () => undefined)

vi.mock('../../api/tickets', async (importOriginal) => {
  const original = await importOriginal<typeof import('../../api/tickets')>()
  return {
    ...original,
    categoriesApi: {
      ...original.categoriesApi,
      list: vi.fn(async () => [{ id: 1, code: 'NETWORK', name: 'Problèmes réseau', requiredSkillCode: 'NETWORK_ADMINISTRATION', active: true }]),
    },
    ticketsApi: {
      ...original.ticketsApi,
      get: vi.fn(async () => currentTicket),
      history: vi.fn(async () => []),
      comments: vi.fn(async () => []),
      attachments: vi.fn(async () => []),
      aiSuggestion: vi.fn(async () => currentSuggestion),
      acceptAiSuggestion: (...args: unknown[]) => acceptAiSuggestion(...(args as [])),
      rejectAiSuggestion: (...args: unknown[]) => rejectAiSuggestion(...(args as [])),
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
    currentSuggestion = null
    acceptAiSuggestion.mockClear()
    rejectAiSuggestion.mockClear()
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

  it("shows the AI suggestion to the admin who can apply or ignore it", async () => {
    currentSuggestion = { id: 1, ticketId: 1, categoryCode: 'NETWORK', priority: 'HIGH', summary: 'Perte du Wi-Fi', similarTicketIds: [7], source: 'LLM', status: 'PENDING', createdAt: '2026-11-23T10:00:00Z' }
    renderPage(makeUser({ id: 1, role: 'ADMIN', email: 'admin@smartops.local' }))
    expect(await screen.findByText("Suggestion de l'IA")).toBeInTheDocument()
    expect(screen.getByText('Perte du Wi-Fi')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '#7' })).toHaveAttribute('href', '/tickets/7')
    expect(screen.getByText(/jamais appliquée sans la décision d'un administrateur/)).toBeInTheDocument()

    await userEvent.click(button('Appliquer la suggestion')!)
    expect(acceptAiSuggestion).toHaveBeenCalledTimes(1)
  })

  it('lets the admin ignore a suggestion', async () => {
    currentSuggestion = { id: 1, ticketId: 1, categoryCode: 'NETWORK', priority: 'HIGH', summary: null, similarTicketIds: [], source: 'FALLBACK', status: 'PENDING', createdAt: '2026-11-23T10:00:00Z' }
    renderPage(makeUser({ id: 1, role: 'ADMIN', email: 'admin@smartops.local' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Ignorer' }))
    expect(rejectAiSuggestion).toHaveBeenCalledTimes(1)
    expect(screen.getByText('Règles automatiques')).toBeInTheDocument()
  })

  it('shows a decided suggestion without any decision button', async () => {
    currentSuggestion = { id: 1, ticketId: 1, categoryCode: 'NETWORK', priority: 'HIGH', summary: null, similarTicketIds: [], source: 'LLM', status: 'ACCEPTED', createdAt: '2026-11-23T10:00:00Z' }
    renderPage(makeUser({ id: 1, role: 'ADMIN', email: 'admin@smartops.local' }))
    expect(await screen.findByText('Appliquée')).toBeInTheDocument()
    expect(button('Appliquer la suggestion')).not.toBeInTheDocument()
  })

  it('lets the assigned technician read the suggestion but not decide, and hides it from the requester', async () => {
    currentSuggestion = { id: 1, ticketId: 1, categoryCode: 'NETWORK', priority: 'HIGH', summary: 'Perte du Wi-Fi', similarTicketIds: [], source: 'LLM', status: 'PENDING', createdAt: '2026-11-23T10:00:00Z' }
    currentTicket = makeTicket({ status: 'ASSIGNED', assignedTo: 20 })
    const { unmount } = renderPage(makeUser({ id: 20, role: 'TECHNICIAN', email: 'tech@smartops.local' }))
    expect(await screen.findByText('Perte du Wi-Fi')).toBeInTheDocument()
    expect(button('Appliquer la suggestion')).not.toBeInTheDocument()
    unmount()

    renderPage(makeUser({ id: 10, role: 'EMPLOYEE' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(screen.queryByText("Suggestion de l'IA")).not.toBeInTheDocument()
  })

  it('shows nothing when no analysis has arrived yet', async () => {
    renderPage(makeUser({ id: 1, role: 'ADMIN', email: 'admin@smartops.local' }))
    await screen.findByRole('heading', { name: /TCK-2026-000001/ })
    expect(screen.queryByText("Suggestion de l'IA")).not.toBeInTheDocument()
  })
})
