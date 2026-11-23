import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { auditApi } from '../../api/audit'
import type { AuditEvent } from '../../api/types'
import { Badge, EmptyState, ErrorState, Input, Modal, PageHeader, PageSpinner, Pagination, Select, ServiceUnavailable, TABLE } from '../../components/ui'
import { getErrorMessage, isServiceUnavailable } from '../../lib/errors'
import { formatDateTime } from '../../lib/format'

const ENTITY_TYPES = ['TICKET', 'INTERVENTION', 'USER', 'NOTIFICATION']

export default function AuditLogsPage() {
  const [entityType, setEntityType] = useState('')
  const [entityId, setEntityId] = useState('')
  const [eventType, setEventType] = useState('')
  const [actorId, setActorId] = useState('')
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<AuditEvent | null>(null)

  const params = {
    entityType: entityType || undefined,
    entityId: entityId || undefined,
    eventType: eventType || undefined,
    actorId: actorId && /^\d+$/.test(actorId) ? Number(actorId) : undefined,
    page,
    size: 20,
  }
  const query = useQuery({ queryKey: ['audit', params], queryFn: () => auditApi.list(params), placeholderData: (previous) => previous, retry: false })
  const reset = (setter: (v: string) => void) => (value: string) => { setter(value); setPage(0) }

  return (
    <div>
      <PageHeader title="Journal d'audit" subtitle="Trace immuable de tous les événements du système (consultation seule)." />
      <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Select aria-label="Type d'entité" value={entityType} onChange={(e) => reset(setEntityType)(e.target.value)}>
          <option value="">Toutes les entités</option>
          {ENTITY_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
        </Select>
        <Input aria-label="Identifiant d'entité" placeholder="Identifiant (ex. 42)" value={entityId} onChange={(e) => reset(setEntityId)(e.target.value)} />
        <Input aria-label="Type d'événement" placeholder="Événement (ex. TicketCreated)" value={eventType} onChange={(e) => reset(setEventType)(e.target.value)} />
        <Input aria-label="Auteur" placeholder="Identifiant de l'auteur" value={actorId} onChange={(e) => reset(setActorId)(e.target.value)} />
      </div>

      {query.isLoading && <PageSpinner />}
      {query.isError && (isServiceUnavailable(query.error) ? <ServiceUnavailable service="Le service d'audit" /> : <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />)}
      {query.data?.content.length === 0 && <EmptyState title="Aucune entrée" hint="Aucun événement ne correspond à ces critères." />}
      {query.data && query.data.content.length > 0 && (
        <>
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Date</th><th className={TABLE.th}>Événement</th><th className={TABLE.th}>Entité</th><th className={TABLE.th}>Auteur</th><th className={TABLE.th}>Service</th><th className={TABLE.th} /></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {query.data.content.map((e) => (
                  <tr key={e.id} className={TABLE.row}>
                    <td className={`${TABLE.td} whitespace-nowrap text-xs`}>{formatDateTime(e.occurredAt)}</td>
                    <td className={`${TABLE.td} font-medium`}>{e.eventType}</td>
                    <td className={TABLE.td}><Badge className="bg-slate-100 text-slate-700">{e.entityType}</Badge> {e.entityId && <span className="text-xs text-slate-500">#{e.entityId}</span>}</td>
                    <td className={TABLE.td}>{e.actorId ?? '—'}</td>
                    <td className={`${TABLE.td} text-xs text-slate-500`}>{e.producer ?? '—'}</td>
                    <td className={`${TABLE.td} text-right`}><button className="text-xs text-brand-600 hover:underline" onClick={() => setSelected(e)}>Détail</button></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="mt-2 text-xs text-slate-500">{query.data.totalElements} entrée(s)</p>
          <Pagination page={query.data.page} totalPages={query.data.totalPages} onChange={setPage} />
        </>
      )}

      <Modal open={!!selected} title={selected ? `${selected.eventType} — ${formatDateTime(selected.occurredAt)}` : ''} onClose={() => setSelected(null)} wide>
        {selected && (
          <div className="space-y-3 text-sm">
            <dl className="grid gap-2 sm:grid-cols-2">
              <div><dt className="text-xs text-slate-500">Identifiant d'événement</dt><dd className="break-all font-mono text-xs">{selected.eventId}</dd></div>
              <div><dt className="text-xs text-slate-500">Corrélation</dt><dd className="break-all font-mono text-xs">{selected.correlationId ?? '—'}</dd></div>
              <div><dt className="text-xs text-slate-500">Clé de routage</dt><dd className="font-mono text-xs">{selected.routingKey ?? '—'}</dd></div>
              <div><dt className="text-xs text-slate-500">Enregistré le</dt><dd>{formatDateTime(selected.recordedAt)}</dd></div>
            </dl>
            <pre className="max-h-80 overflow-auto rounded-lg bg-slate-900 p-3 text-xs text-slate-100">{JSON.stringify(selected.payload, null, 2)}</pre>
          </div>
        )}
      </Modal>
    </div>
  )
}
