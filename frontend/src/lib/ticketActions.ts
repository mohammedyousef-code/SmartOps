import type { Role, Ticket, TicketAction, UserSummary } from '../api/types'
import { ACTION_LABELS } from './format'

export interface ActionDef {
  action: TicketAction
  label: string
  variant: 'primary' | 'secondary' | 'danger'
  /** Ce que l'interface doit demander avant d'envoyer l'action. */
  input: 'none' | 'reason' | 'details'
}

const DEFS: Record<TicketAction, Omit<ActionDef, 'action' | 'label'>> = {
  ACCEPT: { variant: 'primary', input: 'none' },
  REJECT: { variant: 'danger', input: 'reason' },
  HOLD: { variant: 'secondary', input: 'reason' },
  RESUME: { variant: 'primary', input: 'none' },
  RESOLVE: { variant: 'primary', input: 'details' },
  CONFIRM: { variant: 'primary', input: 'none' },
  REOPEN: { variant: 'danger', input: 'reason' },
  CANCEL: { variant: 'danger', input: 'none' },
}

/** Mêmes règles que le ticket-service : le serveur reste l'autorité, l'interface évite seulement les boutons inutiles. */
export function availableActions(ticket: Ticket, user: Pick<UserSummary, 'id' | 'role'>): ActionDef[] {
  const isAssignee = ticket.assignedTo === user.id
  const isCreator = ticket.createdBy === user.id
  const isAdmin = user.role === ('ADMIN' as Role)
  const actions: TicketAction[] = []

  if (isAssignee && (ticket.status === 'ASSIGNED' || ticket.status === 'REOPENED')) actions.push('ACCEPT')
  if (isAssignee && ticket.status === 'ASSIGNED') actions.push('REJECT')
  if (isAssignee && ticket.status === 'IN_PROGRESS') actions.push('HOLD', 'RESOLVE')
  if (isAssignee && ticket.status === 'PENDING') actions.push('RESUME')
  if ((isCreator || isAdmin) && ticket.status === 'RESOLVED') actions.push('CONFIRM')
  if (isCreator && ticket.status === 'RESOLVED') actions.push('REOPEN')
  if ((isCreator || isAdmin) && ticket.status === 'OPEN') actions.push('CANCEL')

  return actions.map((action) => ({ action, label: ACTION_LABELS[action], ...DEFS[action] }))
}

/** L'administrateur peut (ré)assigner tant que le ticket n'est ni en cours, ni résolu, ni clos. */
export function canAssign(ticket: Ticket, role: Role): boolean {
  return role === 'ADMIN' && ['OPEN', 'ASSIGNED', 'REOPENED'].includes(ticket.status)
}

export function canClassify(ticket: Ticket, role: Role): boolean {
  return role === 'ADMIN' && ticket.status !== 'CLOSED'
}

/** Une intervention n'a de sens que sur un ticket assigné à ce technicien et non résolu. */
export function canCreateIntervention(ticket: Ticket, user: Pick<UserSummary, 'id' | 'role'>): boolean {
  return (
    user.role === 'TECHNICIAN' &&
    ticket.assignedTo === user.id &&
    ['ASSIGNED', 'IN_PROGRESS', 'PENDING', 'REOPENED'].includes(ticket.status)
  )
}
