import type { Ticket, UserSummary } from '../api/types'

export function makeTicket(overrides: Partial<Ticket> = {}): Ticket {
  return {
    id: 1,
    reference: 'TCK-2026-000001',
    title: 'Wi-Fi inaccessible',
    description: 'Plus de connexion',
    category: { id: 1, code: 'NETWORK', name: 'Problèmes réseau', requiredSkillCode: 'NETWORK_ADMINISTRATION', active: true },
    departmentId: 1,
    priority: 'MEDIUM',
    status: 'OPEN',
    createdBy: 10,
    createdByEmail: 'emp@smartops.local',
    assignedTo: null,
    estimatedResolutionMinutes: null,
    resolutionDetails: null,
    slaResponseDue: '2026-11-21T12:00:00Z',
    slaResolutionDue: '2026-11-22T08:00:00Z',
    slaPaused: false,
    slaBreached: false,
    firstResponseAt: null,
    resolvedAt: null,
    closedAt: null,
    reopenCount: 0,
    createdAt: '2026-11-21T08:00:00Z',
    updatedAt: '2026-11-21T08:00:00Z',
    ...overrides,
  }
}

export function makeUser(overrides: Partial<UserSummary> = {}): UserSummary {
  return { id: 10, email: 'emp@smartops.local', firstName: 'Sara', lastName: 'Idrissi', role: 'EMPLOYEE', departmentId: 1, ...overrides }
}
