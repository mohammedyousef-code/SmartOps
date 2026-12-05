import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosResponse } from 'axios'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthContext, AuthContextValue } from '../../auth/AuthContext'
import { ToastProvider } from '../../components/Toast'
import { makeTicket, makeUser } from '../../test/factories'
import CreateTicketPage from './CreateTicketPage'

const classify = vi.fn()
const create = vi.fn()

vi.mock('../../api/ai', () => ({ aiApi: { classify: (...args: unknown[]) => classify(...args) } }))
vi.mock('../../api/tickets', () => ({ ticketsApi: { create: (...args: unknown[]) => create(...args), upload: vi.fn() } }))
vi.mock('../../api/hooks', () => ({
  useCategories: () => ({ data: [
    { id: 1, code: 'NETWORK', name: 'Problèmes réseau', requiredSkillCode: 'NETWORK_ADMINISTRATION', active: true },
    { id: 2, code: 'HARDWARE', name: 'Problèmes matériels', requiredSkillCode: 'HARDWARE_REPAIR', active: true },
  ] }),
  useDepartments: () => ({ data: [{ id: 1, name: 'IT', description: null }, { id: 2, name: 'Maintenance', description: null }] }),
}))

function renderPage() {
  const value: AuthContextValue = { user: makeUser({ departmentId: null }), status: 'authenticated', login: vi.fn(), logout: async () => undefined, updateUser: () => undefined }
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <AuthContext.Provider value={value}>
          <MemoryRouter initialEntries={['/employee/tickets/new']}>
            <Routes>
              <Route path="/employee/tickets/new" element={<CreateTicketPage />} />
              <Route path="/tickets/:id" element={<p>Détail du ticket créé</p>} />
            </Routes>
          </MemoryRouter>
        </AuthContext.Provider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

async function fillDescription() {
  await userEvent.type(screen.getByLabelText('Titre'), 'Wi-Fi inaccessible')
  await userEvent.type(screen.getByLabelText('Description'), 'Mon ordinateur ne se connecte plus au Wi-Fi depuis ce matin')
}

describe('CreateTicketPage', () => {
  beforeEach(() => {
    classify.mockReset()
    create.mockReset()
  })

  it('validates the required fields before sending', async () => {
    renderPage()
    await userEvent.click(screen.getByRole('button', { name: 'Créer le ticket' }))
    expect(await screen.findByText('Le titre est obligatoire')).toBeInTheDocument()
    expect(screen.getByText('La description est obligatoire')).toBeInTheDocument()
    expect(screen.getByText('La catégorie est obligatoire')).toBeInTheDocument()
    expect(create).not.toHaveBeenCalled()
  })

  it('fills category, department and priority from the AI suggestion and keeps them editable', async () => {
    classify.mockResolvedValue({ category: 'NETWORK', priority: 'HIGH', incident_type: 'CONNECTIVITY', department: 'IT', required_skills: ['NETWORK_ADMINISTRATION'], source: 'FALLBACK' })
    renderPage()
    await fillDescription()
    await userEvent.click(screen.getByRole('button', { name: "Suggérer avec l'IA" }))

    await waitFor(() => expect(screen.getByLabelText('Catégorie')).toHaveValue('1'))
    expect(screen.getByLabelText('Département')).toHaveValue('1')
    expect(screen.getByLabelText('Priorité')).toHaveValue('HIGH')
    expect(screen.getByRole('status')).toHaveTextContent('Suggestion automatique (mode règles)')
    expect(classify).toHaveBeenCalledWith(expect.stringContaining('Wi-Fi inaccessible'))

    await userEvent.selectOptions(screen.getByLabelText('Catégorie'), '2')
    expect(screen.getByLabelText('Catégorie')).toHaveValue('2')
  })

  it('degrades gracefully when the AI assistant is unavailable', async () => {
    const response = { status: 503, statusText: '', headers: {}, config: {}, data: { detail: 'indisponible' } } as AxiosResponse
    classify.mockRejectedValue(new AxiosError('503', 'ERR', undefined, undefined, response))
    renderPage()
    await fillDescription()
    await userEvent.click(screen.getByRole('button', { name: "Suggérer avec l'IA" }))

    expect(await screen.findByText(/remplissez le formulaire manuellement/)).toBeInTheDocument()
    expect(screen.getByLabelText('Catégorie')).toHaveValue('')
  })

  it('asks for a description before calling the assistant', async () => {
    renderPage()
    await userEvent.click(screen.getByRole('button', { name: "Suggérer avec l'IA" }))
    expect(await screen.findByText(/Décrivez d'abord votre problème/)).toBeInTheDocument()
    expect(classify).not.toHaveBeenCalled()
  })

  it('creates the ticket and opens it', async () => {
    create.mockResolvedValue(makeTicket({ id: 77, reference: 'TCK-2026-000077' }))
    renderPage()
    await fillDescription()
    await userEvent.selectOptions(screen.getByLabelText('Catégorie'), '1')
    await userEvent.click(screen.getByRole('button', { name: 'Créer le ticket' }))

    expect(await screen.findByText('Détail du ticket créé')).toBeInTheDocument()
    expect(create).toHaveBeenCalledWith(expect.objectContaining({ title: 'Wi-Fi inaccessible', categoryId: 1, priority: 'MEDIUM' }))
  })
})
