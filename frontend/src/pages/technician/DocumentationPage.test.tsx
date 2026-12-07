import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosResponse } from 'axios'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { DocumentInfo, Role } from '../../api/types'
import { AuthContext, AuthContextValue } from '../../auth/AuthContext'
import { ToastProvider } from '../../components/Toast'
import { makeUser } from '../../test/factories'
import DocumentationPage from './DocumentationPage'

const documents = vi.fn()
const upload = vi.fn()
const remove = vi.fn()
const ask = vi.fn()

vi.mock('../../api/ai', () => ({
  aiApi: {
    documents: () => documents(),
    uploadDocument: (file: File) => upload(file),
    deleteDocument: (id: number) => remove(id),
    ask: (question: string) => ask(question),
  },
}))

const doc = (overrides: Partial<DocumentInfo> = {}): DocumentInfo => ({
  id: 1, filename: 'guide-wifi.pdf', sizeBytes: 2048, status: 'INDEXED', chunkCount: 3, error: null, createdAt: '2026-12-04T10:00:00Z', ...overrides,
})

function renderPage(role: Role) {
  const value: AuthContextValue = { user: makeUser({ role }), status: 'authenticated', login: vi.fn(), logout: async () => undefined, updateUser: () => undefined }
  return render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <ToastProvider>
        <AuthContext.Provider value={value}><MemoryRouter><DocumentationPage /></MemoryRouter></AuthContext.Provider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

const pdf = (name = 'guide.pdf') => new File(['%PDF-1.4'], name, { type: 'application/pdf' })

describe('DocumentationPage', () => {
  beforeEach(() => {
    documents.mockReset().mockResolvedValue([doc()])
    upload.mockReset().mockResolvedValue(doc({ id: 2, status: 'PROCESSING', chunkCount: 0 }))
    remove.mockReset().mockResolvedValue(undefined)
    ask.mockReset()
  })

  it('lets the admin add and delete documents, with instructions', async () => {
    renderPage('ADMIN')
    expect(await screen.findByText('Ajouter un PDF')).toBeInTheDocument()
    expect(screen.getByText(/20 Mo maximum/)).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Supprimer guide-wifi.pdf' })).toBeInTheDocument()
  })

  it('hides every management control from technicians and managers', async () => {
    for (const role of ['TECHNICIAN', 'MANAGER'] as const) {
      const { unmount } = renderPage(role)
      expect(await screen.findByText('guide-wifi.pdf')).toBeInTheDocument()
      expect(screen.queryByText('Ajouter un PDF')).not.toBeInTheDocument()
      expect(screen.queryByRole('button', { name: /Supprimer/ })).not.toBeInTheDocument()
      unmount()
    }
  })

  it('shows readable statuses, including the indexing error', async () => {
    documents.mockResolvedValue([
      doc({ id: 1, status: 'INDEXED', chunkCount: 3 }),
      doc({ id: 2, filename: 'nouveau.pdf', status: 'PROCESSING', chunkCount: 0 }),
      doc({ id: 3, filename: 'scan.pdf', status: 'FAILED', chunkCount: 0, error: 'Aucun texte extractible' }),
    ])
    renderPage('ADMIN')
    expect(await screen.findByText('Indexé · 3 passages')).toBeInTheDocument()
    expect(screen.getByText('Indexation en cours…')).toBeInTheDocument()
    expect(screen.getByText('Échec')).toBeInTheDocument()
    expect(screen.getByText('Aucun texte extractible')).toBeInTheDocument()
  })

  it('uploads a PDF but refuses other file types without calling the API', async () => {
    const user = userEvent.setup({ applyAccept: false })
    renderPage('ADMIN')
    const input = await screen.findByLabelText(/Ajouter un PDF/)

    await user.upload(input, new File(['x'], 'virus.exe', { type: 'application/octet-stream' }))
    expect(await screen.findByText('Seuls les fichiers PDF sont acceptés')).toBeInTheDocument()
    expect(upload).not.toHaveBeenCalled()

    await user.upload(input, pdf('procedure.pdf'))
    await waitFor(() => expect(upload).toHaveBeenCalledTimes(1))
    expect(upload.mock.calls[0][0].name).toBe('procedure.pdf')
    expect(await screen.findByText('Document envoyé : indexation en cours')).toBeInTheDocument()
  })

  it('asks for confirmation before deleting a document', async () => {
    renderPage('ADMIN')
    await userEvent.click(await screen.findByRole('button', { name: 'Supprimer guide-wifi.pdf' }))
    const dialog = screen.getByRole('dialog', { name: 'Supprimer ce document ?' })
    expect(remove).not.toHaveBeenCalled()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Confirmer la suppression' }))
    await waitFor(() => expect(remove).toHaveBeenCalledWith(1))
  })

  it('shows the answer with its sources, and warns when the documentation is insufficient', async () => {
    ask.mockResolvedValueOnce({ answer: 'Débranchez 10 secondes [1].', sufficient: true, sources: [{ documentId: 1, filename: 'guide-wifi.pdf', page: 4, excerpt: 'Débrancher l’alimentation' }] })
    renderPage('TECHNICIAN')
    await userEvent.type(await screen.findByLabelText('Question'), 'Comment redémarrer le wifi ?')
    await userEvent.click(screen.getByRole('button', { name: 'Rechercher' }))
    expect(await screen.findByText('Débranchez 10 secondes [1].')).toBeInTheDocument()
    expect(screen.getByText('p. 4')).toBeInTheDocument()

    ask.mockResolvedValueOnce({ answer: 'La documentation disponible ne contient pas…', sufficient: false, sources: [] })
    await userEvent.click(screen.getByRole('button', { name: 'Rechercher' }))
    expect(await screen.findByText(/ne permet pas de répondre avec certitude/)).toBeInTheDocument()
  })

  it('degrades gracefully when the AI service is down', async () => {
    const response = { status: 503, statusText: '', headers: {}, config: {}, data: {} } as AxiosResponse
    documents.mockRejectedValue(new AxiosError('503', 'ERR', undefined, undefined, response))
    renderPage('TECHNICIAN')
    expect(await screen.findByText(/Le service documentaire/)).toBeInTheDocument()
    expect(screen.getByLabelText('Question')).toBeInTheDocument()
  })
})
