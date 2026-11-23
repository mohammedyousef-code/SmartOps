import type { Ticket } from '../api/types'
import { slaRemaining } from './format'

const ACTIVE = ['OPEN', 'ASSIGNED', 'IN_PROGRESS', 'PENDING', 'REOPENED']

export function countByStatus(tickets: Ticket[]): Record<string, number> {
  const counts: Record<string, number> = {}
  for (const ticket of tickets) counts[ticket.status] = (counts[ticket.status] ?? 0) + 1
  return counts
}

export function activeTickets(tickets: Ticket[]): Ticket[] {
  return tickets.filter((t) => ACTIVE.includes(t.status))
}

/** Tickets actifs dont l'échéance SLA est dépassée ou à moins d'une heure (hors tickets en pause). */
export function urgentTickets(tickets: Ticket[], now: Date = new Date()): Ticket[] {
  return activeTickets(tickets).filter((t) => {
    if (t.slaPaused) return false
    const sla = slaRemaining(t.slaResolutionDue, now)
    return sla.overdue || sla.urgent
  })
}

export interface MonthPoint { key: string; name: string; value: number }

/** Nombre de tickets créés par mois sur les `months` derniers mois (mois courant inclus). */
export function monthlyEvolution(tickets: Ticket[], months = 6, now: Date = new Date()): MonthPoint[] {
  const points: MonthPoint[] = []
  for (let offset = months - 1; offset >= 0; offset--) {
    const date = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - offset, 1))
    const key = `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, '0')}`
    const name = date.toLocaleDateString('fr-FR', { month: 'short', year: '2-digit', timeZone: 'UTC' })
    points.push({ key, name, value: 0 })
  }
  for (const ticket of tickets) {
    const created = new Date(ticket.createdAt)
    const key = `${created.getUTCFullYear()}-${String(created.getUTCMonth() + 1).padStart(2, '0')}`
    const point = points.find((p) => p.key === key)
    if (point) point.value++
  }
  return points
}

function normalize(title: string): string {
  return title.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/\s+/g, ' ').trim()
}

/** Incidents récurrents : titres identiques (insensible à la casse et aux accents) apparaissant au moins `min` fois. */
export function recurringTitles(tickets: Ticket[], min = 2, limit = 5): { title: string; count: number }[] {
  const groups = new Map<string, { title: string; count: number }>()
  for (const ticket of tickets) {
    const key = normalize(ticket.title)
    const group = groups.get(key)
    if (group) group.count++
    else groups.set(key, { title: ticket.title, count: 1 })
  }
  return [...groups.values()].filter((g) => g.count >= min).sort((a, b) => b.count - a.count).slice(0, limit)
}
