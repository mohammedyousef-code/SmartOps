import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { PriorityBadge, SlaBadge, StatusBadge } from './badges'
import { ErrorState, Modal, Pagination, ServiceUnavailable } from './ui'

describe('badges', () => {
  it('shows the French label of a status and a priority', () => {
    render(<><StatusBadge status="IN_PROGRESS" /><PriorityBadge priority="CRITICAL" /></>)
    expect(screen.getByText('En cours')).toBeInTheDocument()
    expect(screen.getByText('Critique')).toBeInTheDocument()
  })

  it('flags an overdue SLA in red and hides it for finished tickets', () => {
    const { rerender } = render(<SlaBadge dueIso="2020-01-01T00:00:00Z" />)
    expect(screen.getByText(/dépassé de/)).toHaveClass('text-red-600')
    rerender(<SlaBadge dueIso="2020-01-01T00:00:00Z" finished />)
    expect(screen.queryByText(/dépassé de/)).not.toBeInTheDocument()
    rerender(<SlaBadge dueIso="2020-01-01T00:00:00Z" paused />)
    expect(screen.getByText('SLA en pause')).toBeInTheDocument()
  })
})

describe('Modal', () => {
  it('renders nothing when closed and closes on Escape', async () => {
    const onClose = vi.fn()
    const { rerender } = render(<Modal open={false} title="Titre" onClose={onClose}>Contenu</Modal>)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    rerender(<Modal open title="Titre" onClose={onClose}>Contenu</Modal>)
    expect(screen.getByRole('dialog', { name: 'Titre' })).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')
    expect(onClose).toHaveBeenCalled()
  })
})

describe('Pagination', () => {
  it('is hidden for a single page and navigates otherwise', async () => {
    const onChange = vi.fn()
    const { rerender } = render(<Pagination page={0} totalPages={1} onChange={onChange} />)
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()

    rerender(<Pagination page={1} totalPages={3} onChange={onChange} />)
    expect(screen.getByText('Page 2 sur 3')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: /Suivant/ }))
    expect(onChange).toHaveBeenCalledWith(2)
    await userEvent.click(screen.getByRole('button', { name: /Précédent/ }))
    expect(onChange).toHaveBeenCalledWith(0)
  })
})

describe('error states', () => {
  it('offers a retry button', async () => {
    const retry = vi.fn()
    render(<ErrorState message="Serveur injoignable" onRetry={retry} />)
    expect(screen.getByRole('alert')).toHaveTextContent('Serveur injoignable')
    await userEvent.click(screen.getByRole('button', { name: 'Réessayer' }))
    expect(retry).toHaveBeenCalled()
  })

  it('explains that an optional service is unavailable without blocking the rest', () => {
    render(<ServiceUnavailable service="Le service d'analyse IA" />)
    expect(screen.getByRole('status')).toHaveTextContent("Le service d'analyse IA temporairement indisponible")
  })
})
