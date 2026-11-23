import { Link } from 'react-router-dom'
import type { Ticket } from '../api/types'
import { formatDateTime } from '../lib/format'
import { PriorityBadge, SlaBadge, StatusBadge } from './badges'
import { TABLE } from './ui'

const FINISHED = ['RESOLVED', 'CLOSED']

export function TicketTable({ tickets, showCreator }: { tickets: Ticket[]; showCreator?: boolean }) {
  return (
    <div className={TABLE.wrapper}>
      <table className={TABLE.table}>
        <thead className={TABLE.head}>
          <tr>
            <th className={TABLE.th}>Référence</th>
            <th className={TABLE.th}>Titre</th>
            <th className={TABLE.th}>Catégorie</th>
            <th className={TABLE.th}>Priorité</th>
            <th className={TABLE.th}>Statut</th>
            {showCreator && <th className={TABLE.th}>Demandeur</th>}
            <th className={TABLE.th}>SLA</th>
            <th className={TABLE.th}>Créé le</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100">
          {tickets.map((ticket) => (
            <tr key={ticket.id} className={TABLE.row}>
              <td className={`${TABLE.td} whitespace-nowrap font-mono text-xs`}>
                <Link className="text-brand-600 hover:underline" to={`/tickets/${ticket.id}`}>{ticket.reference}</Link>
              </td>
              <td className={`${TABLE.td} max-w-xs truncate font-medium text-slate-900`}>{ticket.title}</td>
              <td className={TABLE.td}>{ticket.category.name}</td>
              <td className={TABLE.td}><PriorityBadge priority={ticket.priority} /></td>
              <td className={TABLE.td}><StatusBadge status={ticket.status} /></td>
              {showCreator && <td className={`${TABLE.td} text-xs text-slate-500`}>{ticket.createdByEmail}</td>}
              <td className={TABLE.td}><SlaBadge dueIso={ticket.slaResolutionDue} paused={ticket.slaPaused} finished={FINISHED.includes(ticket.status)} /></td>
              <td className={`${TABLE.td} whitespace-nowrap text-xs text-slate-500`}>{formatDateTime(ticket.createdAt)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
