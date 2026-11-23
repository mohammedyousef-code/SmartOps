import { describe, expect, it } from 'vitest'
import { makeTicket } from '../test/factories'
import { activeTickets, countByStatus, monthlyEvolution, recurringTitles, urgentTickets } from './analytics'

describe('countByStatus / activeTickets', () => {
  const tickets = [makeTicket({ status: 'OPEN' }), makeTicket({ status: 'OPEN' }), makeTicket({ status: 'RESOLVED' }), makeTicket({ status: 'CLOSED' })]
  it('counts tickets per status', () => {
    expect(countByStatus(tickets)).toEqual({ OPEN: 2, RESOLVED: 1, CLOSED: 1 })
  })
  it('keeps only tickets still being handled', () => {
    expect(activeTickets(tickets)).toHaveLength(2)
  })
})

describe('urgentTickets', () => {
  const now = new Date('2026-11-21T10:00:00Z')
  it('selects overdue or soon-due active tickets, ignoring paused and finished ones', () => {
    const overdue = makeTicket({ id: 1, status: 'IN_PROGRESS', slaResolutionDue: '2026-11-21T09:00:00Z' })
    const soon = makeTicket({ id: 2, status: 'ASSIGNED', slaResolutionDue: '2026-11-21T10:40:00Z' })
    const later = makeTicket({ id: 3, status: 'ASSIGNED', slaResolutionDue: '2026-11-23T10:00:00Z' })
    const paused = makeTicket({ id: 4, status: 'PENDING', slaPaused: true, slaResolutionDue: '2026-11-21T09:00:00Z' })
    const resolved = makeTicket({ id: 5, status: 'RESOLVED', slaResolutionDue: '2026-11-21T09:00:00Z' })
    expect(urgentTickets([overdue, soon, later, paused, resolved], now).map((t) => t.id)).toEqual([1, 2])
  })
})

describe('monthlyEvolution', () => {
  const now = new Date('2026-11-21T10:00:00Z')
  it('buckets tickets by creation month over the last N months, oldest first', () => {
    const tickets = [
      makeTicket({ createdAt: '2026-11-02T08:00:00Z' }),
      makeTicket({ createdAt: '2026-11-15T08:00:00Z' }),
      makeTicket({ createdAt: '2026-09-30T23:00:00Z' }),
      makeTicket({ createdAt: '2025-01-01T00:00:00Z' }),
    ]
    const points = monthlyEvolution(tickets, 3, now)
    expect(points.map((p) => p.key)).toEqual(['2026-09', '2026-10', '2026-11'])
    expect(points.map((p) => p.value)).toEqual([1, 0, 2])
  })
})

describe('recurringTitles', () => {
  it('groups identical titles ignoring case and accents, most frequent first', () => {
    const tickets = [
      makeTicket({ title: 'Imprimante en panne' }),
      makeTicket({ title: 'imprimante EN panne ' }),
      makeTicket({ title: 'Imprimante en panne' }),
      makeTicket({ title: 'Écran noir' }),
      makeTicket({ title: 'ecran noir' }),
      makeTicket({ title: 'Titre unique' }),
    ]
    expect(recurringTitles(tickets)).toEqual([
      { title: 'Imprimante en panne', count: 3 },
      { title: 'Écran noir', count: 2 },
    ])
  })
  it('returns nothing when no title repeats', () => {
    expect(recurringTitles([makeTicket({ title: 'A' }), makeTicket({ title: 'B' })])).toEqual([])
  })
})
