import type { InterventionStatus, Priority, TicketStatus } from '../api/types'
import { INTERVENTION_LABELS, PRIORITY_LABELS, PRIORITY_STYLES, STATUS_LABELS, STATUS_STYLES, slaRemaining } from '../lib/format'
import { Badge, cx } from './ui'

export function StatusBadge({ status }: { status: TicketStatus }) {
  return <Badge className={STATUS_STYLES[status]}>{STATUS_LABELS[status]}</Badge>
}

export function PriorityBadge({ priority }: { priority: Priority }) {
  return <Badge className={PRIORITY_STYLES[priority]}>{PRIORITY_LABELS[priority]}</Badge>
}

const INTERVENTION_STYLES: Record<InterventionStatus, string> = {
  PLANNED: 'bg-slate-100 text-slate-700',
  IN_PROGRESS: 'bg-amber-100 text-amber-800',
  COMPLETED: 'bg-emerald-100 text-emerald-800',
  CANCELLED: 'bg-slate-200 text-slate-500',
}

export function InterventionBadge({ status }: { status: InterventionStatus }) {
  return <Badge className={INTERVENTION_STYLES[status]}>{INTERVENTION_LABELS[status]}</Badge>
}

/** Indicateur SLA : rouge si dépassé, orange si l'échéance approche, masqué pour les tickets terminés. */
export function SlaBadge({ dueIso, paused, finished }: { dueIso: string; paused?: boolean; finished?: boolean }) {
  if (finished) return <span className="text-xs text-slate-400">—</span>
  if (paused) return <Badge className="bg-slate-200 text-slate-700">SLA en pause</Badge>
  const sla = slaRemaining(dueIso)
  return (
    <span className={cx('text-xs font-medium', sla.overdue ? 'text-red-600' : sla.urgent ? 'text-amber-600' : 'text-slate-500')}>
      {sla.label}
    </span>
  )
}
