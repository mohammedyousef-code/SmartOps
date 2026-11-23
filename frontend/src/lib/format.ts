import type { Availability, InterventionStatus, Priority, TicketAction, TicketStatus } from '../api/types'

export const STATUS_LABELS: Record<TicketStatus, string> = {
  OPEN: 'Ouvert',
  ASSIGNED: 'Assigné',
  IN_PROGRESS: 'En cours',
  PENDING: 'En attente',
  RESOLVED: 'Résolu',
  CLOSED: 'Clos',
  REOPENED: 'Rouvert',
}

export const PRIORITY_LABELS: Record<Priority, string> = {
  LOW: 'Basse',
  MEDIUM: 'Moyenne',
  HIGH: 'Haute',
  CRITICAL: 'Critique',
}

export const ACTION_LABELS: Record<TicketAction, string> = {
  ACCEPT: 'Accepter',
  REJECT: 'Refuser',
  HOLD: 'Mettre en attente',
  RESUME: 'Reprendre',
  RESOLVE: 'Marquer comme résolu',
  CONFIRM: 'Confirmer la résolution',
  REOPEN: 'Rouvrir',
  CANCEL: 'Annuler le ticket',
}

export const INTERVENTION_LABELS: Record<InterventionStatus, string> = {
  PLANNED: 'Planifiée',
  IN_PROGRESS: 'En cours',
  COMPLETED: 'Terminée',
  CANCELLED: 'Annulée',
}

export const AVAILABILITY_LABELS: Record<Availability, string> = {
  AVAILABLE: 'Disponible',
  BUSY: 'Occupé',
  OFF_DUTY: 'Hors service',
}

export const STATUS_STYLES: Record<TicketStatus, string> = {
  OPEN: 'bg-sky-100 text-sky-800',
  ASSIGNED: 'bg-indigo-100 text-indigo-800',
  IN_PROGRESS: 'bg-amber-100 text-amber-800',
  PENDING: 'bg-slate-200 text-slate-700',
  RESOLVED: 'bg-emerald-100 text-emerald-800',
  CLOSED: 'bg-slate-100 text-slate-500',
  REOPENED: 'bg-rose-100 text-rose-800',
}

export const PRIORITY_STYLES: Record<Priority, string> = {
  LOW: 'bg-slate-100 text-slate-700',
  MEDIUM: 'bg-sky-100 text-sky-800',
  HIGH: 'bg-orange-100 text-orange-800',
  CRITICAL: 'bg-red-100 text-red-800',
}

export function formatDateTime(iso: string | null | undefined): string {
  if (!iso) return '—'
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })
}

export function formatDuration(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined) return '—'
  const rounded = Math.round(minutes)
  if (rounded < 60) return `${rounded} min`
  const hours = Math.floor(rounded / 60)
  const rest = rounded % 60
  if (hours < 24) return rest ? `${hours} h ${rest} min` : `${hours} h`
  const days = Math.floor(hours / 24)
  const remainingHours = hours % 24
  return remainingHours ? `${days} j ${remainingHours} h` : `${days} j`
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} o`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} Ko`
  return `${(bytes / (1024 * 1024)).toFixed(1)} Mo`
}

export function formatPercent(value: number | null | undefined): string {
  return value === null || value === undefined ? '—' : `${value.toFixed(1)} %`
}

export interface SlaRemaining {
  label: string
  overdue: boolean
  urgent: boolean
}

/** Temps restant avant une échéance SLA (« 2 h 10 min restantes » / « dépassé de 35 min »). */
export function slaRemaining(dueIso: string, now: Date = new Date()): SlaRemaining {
  const diffMinutes = Math.round((new Date(dueIso).getTime() - now.getTime()) / 60000)
  if (diffMinutes < 0) return { label: `dépassé de ${formatDuration(-diffMinutes)}`, overdue: true, urgent: true }
  return { label: `${formatDuration(diffMinutes)} restantes`, overdue: false, urgent: diffMinutes <= 60 }
}

export function fullName(user: { firstName: string; lastName: string }): string {
  return `${user.firstName} ${user.lastName}`.trim()
}
