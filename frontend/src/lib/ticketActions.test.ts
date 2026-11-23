import { describe, expect, it } from 'vitest'
import { makeTicket } from '../test/factories'
import { availableActions, canAssign, canClassify, canCreateIntervention } from './ticketActions'

const names = (actions: ReturnType<typeof availableActions>) => actions.map((a) => a.action)

describe('availableActions (miroir des règles du ticket-service)', () => {
  it('lets the assignee accept or reject an assigned ticket', () => {
    const ticket = makeTicket({ status: 'ASSIGNED', assignedTo: 20 })
    expect(names(availableActions(ticket, { id: 20, role: 'TECHNICIAN' }))).toEqual(['ACCEPT', 'REJECT'])
  })

  it('offers hold and resolve while the work is in progress, and resume when pending', () => {
    expect(names(availableActions(makeTicket({ status: 'IN_PROGRESS', assignedTo: 20 }), { id: 20, role: 'TECHNICIAN' }))).toEqual(['HOLD', 'RESOLVE'])
    expect(names(availableActions(makeTicket({ status: 'PENDING', assignedTo: 20 }), { id: 20, role: 'TECHNICIAN' }))).toEqual(['RESUME'])
  })

  it('lets the creator confirm or reopen a resolved ticket, but an admin only confirm', () => {
    const resolved = makeTicket({ status: 'RESOLVED', createdBy: 10, assignedTo: 20 })
    expect(names(availableActions(resolved, { id: 10, role: 'EMPLOYEE' }))).toEqual(['CONFIRM', 'REOPEN'])
    expect(names(availableActions(resolved, { id: 1, role: 'ADMIN' }))).toEqual(['CONFIRM'])
  })

  it('lets the creator or an admin cancel an open ticket only', () => {
    expect(names(availableActions(makeTicket({ status: 'OPEN' }), { id: 10, role: 'EMPLOYEE' }))).toEqual(['CANCEL'])
    expect(names(availableActions(makeTicket({ status: 'OPEN' }), { id: 1, role: 'ADMIN' }))).toEqual(['CANCEL'])
    expect(names(availableActions(makeTicket({ status: 'ASSIGNED', assignedTo: 20 }), { id: 10, role: 'EMPLOYEE' }))).toEqual([])
  })

  it('offers nothing to unrelated users or on closed tickets', () => {
    expect(availableActions(makeTicket({ status: 'IN_PROGRESS', assignedTo: 20 }), { id: 99, role: 'TECHNICIAN' })).toEqual([])
    expect(availableActions(makeTicket({ status: 'CLOSED', assignedTo: 20 }), { id: 20, role: 'TECHNICIAN' })).toEqual([])
  })

  it('asks for the right input before sending', () => {
    const actions = availableActions(makeTicket({ status: 'IN_PROGRESS', assignedTo: 20 }), { id: 20, role: 'TECHNICIAN' })
    expect(actions.find((a) => a.action === 'HOLD')?.input).toBe('reason')
    expect(actions.find((a) => a.action === 'RESOLVE')?.input).toBe('details')
  })
})

describe('role-based capabilities', () => {
  it('allows assignment by admins on open, assigned and reopened tickets only', () => {
    expect(canAssign(makeTicket({ status: 'OPEN' }), 'ADMIN')).toBe(true)
    expect(canAssign(makeTicket({ status: 'REOPENED' }), 'ADMIN')).toBe(true)
    expect(canAssign(makeTicket({ status: 'IN_PROGRESS' }), 'ADMIN')).toBe(false)
    expect(canAssign(makeTicket({ status: 'OPEN' }), 'MANAGER')).toBe(false)
  })

  it('allows classification by admins unless the ticket is closed', () => {
    expect(canClassify(makeTicket({ status: 'OPEN' }), 'ADMIN')).toBe(true)
    expect(canClassify(makeTicket({ status: 'CLOSED' }), 'ADMIN')).toBe(false)
    expect(canClassify(makeTicket({ status: 'OPEN' }), 'TECHNICIAN')).toBe(false)
  })

  it('allows an intervention only for the assigned technician on a workable ticket', () => {
    const ticket = makeTicket({ status: 'IN_PROGRESS', assignedTo: 20 })
    expect(canCreateIntervention(ticket, { id: 20, role: 'TECHNICIAN' })).toBe(true)
    expect(canCreateIntervention(ticket, { id: 21, role: 'TECHNICIAN' })).toBe(false)
    expect(canCreateIntervention(ticket, { id: 20, role: 'ADMIN' })).toBe(false)
    expect(canCreateIntervention(makeTicket({ status: 'RESOLVED', assignedTo: 20 }), { id: 20, role: 'TECHNICIAN' })).toBe(false)
  })
})
