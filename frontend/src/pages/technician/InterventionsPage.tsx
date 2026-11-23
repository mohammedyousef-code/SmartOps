import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { interventionsApi } from '../../api/interventions'
import type { InterventionStatus } from '../../api/types'
import { InterventionBadge } from '../../components/badges'
import { EmptyState, ErrorState, PageHeader, PageSpinner, Pagination, Select, TABLE } from '../../components/ui'
import { INTERVENTION_LABELS, formatDateTime, formatDuration } from '../../lib/format'
import { getErrorMessage, isServiceUnavailable } from '../../lib/errors'
import { ServiceUnavailable } from '../../components/ui'

/** Liste des interventions ; `reportsOnly` affiche uniquement les interventions terminées avec leur rapport. */
export default function InterventionsPage({ reportsOnly = false }: { reportsOnly?: boolean }) {
  const [status, setStatus] = useState<InterventionStatus | ''>(reportsOnly ? 'COMPLETED' : '')
  const [page, setPage] = useState(0)
  const query = useQuery({
    queryKey: ['interventions', 'list', status, page],
    queryFn: () => interventionsApi.list({ status: status || undefined, page, size: 15 }),
    placeholderData: (previous) => previous,
    retry: false,
  })

  return (
    <div>
      <PageHeader
        title={reportsOnly ? "Rapports d'intervention" : 'Mes interventions'}
        subtitle={reportsOnly ? 'Historique des interventions terminées et de leurs comptes rendus.' : 'Suivi de vos interventions en cours et passées.'}
        actions={!reportsOnly && (
          <Select aria-label="Statut" value={status} onChange={(e) => { setStatus(e.target.value as InterventionStatus | ''); setPage(0) }}>
            <option value="">Tous les statuts</option>
            {(Object.keys(INTERVENTION_LABELS) as InterventionStatus[]).map((s) => <option key={s} value={s}>{INTERVENTION_LABELS[s]}</option>)}
          </Select>
        )}
      />
      {query.isLoading && <PageSpinner />}
      {query.isError && (isServiceUnavailable(query.error)
        ? <ServiceUnavailable service="Le service des interventions" />
        : <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />)}
      {query.data?.content.length === 0 && (
        <EmptyState title="Aucune intervention" hint="Créez une intervention depuis la page d'un ticket qui vous est assigné." />
      )}
      {query.data && query.data.content.length > 0 && (
        <>
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}>
                <tr>
                  <th className={TABLE.th}>N°</th><th className={TABLE.th}>Ticket</th><th className={TABLE.th}>Description</th>
                  <th className={TABLE.th}>Statut</th><th className={TABLE.th}>Durée</th><th className={TABLE.th}>Créée le</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {query.data.content.map((i) => (
                  <tr key={i.id} className={TABLE.row}>
                    <td className={TABLE.td}><Link className="text-brand-600 hover:underline" to={`/interventions/${i.id}`}>#{i.id}</Link></td>
                    <td className={TABLE.td}><Link className="text-brand-600 hover:underline" to={`/tickets/${i.ticketId}`}>{i.ticketReference ?? `#${i.ticketId}`}</Link></td>
                    <td className={`${TABLE.td} max-w-md`}>
                      <p className="truncate">{i.description}</p>
                      {reportsOnly && i.resolutionReport && <p className="mt-1 line-clamp-2 text-xs text-slate-500">Rapport : {i.resolutionReport}</p>}
                    </td>
                    <td className={TABLE.td}><InterventionBadge status={i.status} /></td>
                    <td className={TABLE.td}>{formatDuration(i.durationMinutes)}</td>
                    <td className={`${TABLE.td} text-xs text-slate-500`}>{formatDateTime(i.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={query.data.page} totalPages={query.data.totalPages} onChange={setPage} />
        </>
      )}
    </div>
  )
}
