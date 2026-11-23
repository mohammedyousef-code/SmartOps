import { useQuery } from '@tanstack/react-query'
import { ReactNode, useState } from 'react'
import { Link } from 'react-router-dom'
import { useCategories } from '../../api/hooks'
import { TicketQuery, ticketsApi } from '../../api/tickets'
import type { Priority, TicketStatus } from '../../api/types'
import { TicketTable } from '../../components/TicketTable'
import { Button, EmptyState, ErrorState, Input, PageHeader, PageSpinner, Pagination, Select } from '../../components/ui'
import { PRIORITY_LABELS, STATUS_LABELS } from '../../lib/format'
import { getErrorMessage } from '../../lib/errors'

interface Props {
  title: string
  subtitle?: string
  /** Filtres imposés (ex. assignedTo pour un technicien). */
  fixed?: Partial<TicketQuery>
  showCreator?: boolean
  createLink?: string
  extraActions?: ReactNode
}

export default function TicketListPage({ title, subtitle, fixed, showCreator, createLink, extraActions }: Props) {
  const [status, setStatus] = useState<TicketStatus | ''>('')
  const [priority, setPriority] = useState<Priority | ''>('')
  const [categoryId, setCategoryId] = useState('')
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const categories = useCategories()

  const params: TicketQuery = {
    ...fixed,
    status: status || undefined,
    priority: priority || undefined,
    categoryId: categoryId ? Number(categoryId) : undefined,
    q: q || undefined,
    page,
    size: 15,
  }
  const query = useQuery({ queryKey: ['tickets', params], queryFn: () => ticketsApi.list(params), placeholderData: (previous) => previous })

  function reset<T>(setter: (value: T) => void) {
    return (value: T) => {
      setter(value)
      setPage(0)
    }
  }

  return (
    <div>
      <PageHeader
        title={title}
        subtitle={subtitle}
        actions={<>{extraActions}{createLink && <Link to={createLink}><Button>Nouveau ticket</Button></Link>}</>}
      />
      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Input aria-label="Rechercher" placeholder="Rechercher (titre, référence)…" value={q} onChange={(e) => reset(setQ)(e.target.value)} />
        <Select aria-label="Statut" value={status} onChange={(e) => reset(setStatus)(e.target.value as TicketStatus | '')}>
          <option value="">Tous les statuts</option>
          {(Object.keys(STATUS_LABELS) as TicketStatus[]).map((s) => <option key={s} value={s}>{STATUS_LABELS[s]}</option>)}
        </Select>
        <Select aria-label="Priorité" value={priority} onChange={(e) => reset(setPriority)(e.target.value as Priority | '')}>
          <option value="">Toutes les priorités</option>
          {(Object.keys(PRIORITY_LABELS) as Priority[]).map((p) => <option key={p} value={p}>{PRIORITY_LABELS[p]}</option>)}
        </Select>
        <Select aria-label="Catégorie" value={categoryId} onChange={(e) => reset(setCategoryId)(e.target.value)}>
          <option value="">Toutes les catégories</option>
          {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </Select>
      </div>

      {query.isLoading && <PageSpinner />}
      {query.isError && <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />}
      {query.data && query.data.content.length === 0 && (
        <EmptyState title="Aucun ticket" hint="Aucun ticket ne correspond à ces critères." />
      )}
      {query.data && query.data.content.length > 0 && (
        <>
          <TicketTable tickets={query.data.content} showCreator={showCreator} />
          <p className="mt-2 text-xs text-slate-500">{query.data.totalElements} ticket(s)</p>
          <Pagination page={query.data.page} totalPages={query.data.totalPages} onChange={setPage} />
        </>
      )}
    </div>
  )
}
