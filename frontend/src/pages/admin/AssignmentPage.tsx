import { useQueries, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ticketsApi } from '../../api/tickets'
import type { Ticket } from '../../api/types'
import { PriorityBadge, SlaBadge } from '../../components/badges'
import { Button, EmptyState, ErrorState, PageHeader, PageSpinner, TABLE } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { formatDateTime } from '../../lib/format'
import { AssignDialog } from '../shared/TicketDetailPage'

const PRIORITY_ORDER = { CRITICAL: 0, HIGH: 1, MEDIUM: 2, LOW: 3 } as const

/** Tickets à assigner (ouverts ou rouverts), les plus urgents d'abord. */
export default function AssignmentPage() {
  const queryClient = useQueryClient()
  const [target, setTarget] = useState<Ticket | null>(null)
  const results = useQueries({
    queries: (['OPEN', 'REOPENED'] as const).map((status) => ({
      queryKey: ['tickets', 'to-assign', status],
      queryFn: () => ticketsApi.list({ status, size: 50 }),
    })),
  })

  const loading = results.some((r) => r.isLoading)
  const failed = results.find((r) => r.isError)
  const tickets = results.flatMap((r) => r.data?.content ?? []).sort(
    (a, b) => PRIORITY_ORDER[a.priority] - PRIORITY_ORDER[b.priority] || a.slaResolutionDue.localeCompare(b.slaResolutionDue),
  )

  return (
    <div>
      <PageHeader title="Assignation" subtitle="Tickets en attente d'un technicien. L'IA et le classement ne font que suggérer : vous décidez." />
      {loading && <PageSpinner />}
      {failed && <ErrorState message={getErrorMessage(failed.error)} onRetry={() => results.forEach((r) => void r.refetch())} />}
      {!loading && !failed && tickets.length === 0 && <EmptyState title="Aucun ticket à assigner" hint="Tous les tickets ouverts ont un technicien." />}
      {tickets.length > 0 && (
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Référence</th><th className={TABLE.th}>Titre</th><th className={TABLE.th}>Catégorie</th><th className={TABLE.th}>Priorité</th><th className={TABLE.th}>SLA</th><th className={TABLE.th}>Créé le</th><th className={TABLE.th} /></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {tickets.map((t) => (
                <tr key={t.id} className={TABLE.row}>
                  <td className={`${TABLE.td} font-mono text-xs`}><Link className="text-brand-600 hover:underline" to={`/tickets/${t.id}`}>{t.reference}</Link></td>
                  <td className={`${TABLE.td} max-w-xs truncate font-medium`}>{t.title}</td>
                  <td className={TABLE.td}>{t.category.name}</td>
                  <td className={TABLE.td}><PriorityBadge priority={t.priority} /></td>
                  <td className={TABLE.td}><SlaBadge dueIso={t.slaResolutionDue} paused={t.slaPaused} /></td>
                  <td className={`${TABLE.td} text-xs text-slate-500`}>{formatDateTime(t.createdAt)}</td>
                  <td className={`${TABLE.td} text-right`}><Button small onClick={() => setTarget(t)}>Assigner</Button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {target && (
        <AssignDialog ticket={target} onClose={() => setTarget(null)} onDone={async () => { await queryClient.invalidateQueries({ queryKey: ['tickets'] }); await queryClient.invalidateQueries({ queryKey: ['stats'] }) }} />
      )}
    </div>
  )
}
