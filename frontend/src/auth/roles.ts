import type { Role } from '../api/types'

export const ROLE_LABELS: Record<Role, string> = {
  ADMIN: 'Administrateur',
  EMPLOYEE: 'Employé',
  TECHNICIAN: 'Technicien',
  MANAGER: 'Manager',
}

export function homePathFor(role: Role): string {
  switch (role) {
    case 'ADMIN': return '/admin'
    case 'MANAGER': return '/manager'
    case 'TECHNICIAN': return '/technician'
    default: return '/employee'
  }
}

export interface NavItem {
  to: string
  label: string
  end?: boolean
}

const COMMON: NavItem[] = [
  { to: '/notifications', label: 'Notifications' },
  { to: '/profile', label: 'Mon profil' },
]

export function navFor(role: Role): NavItem[] {
  switch (role) {
    case 'ADMIN':
      return [
        { to: '/admin', label: 'Tableau de bord', end: true },
        { to: '/admin/users', label: 'Utilisateurs' },
        { to: '/admin/departments', label: 'Départements' },
        { to: '/admin/technicians', label: 'Techniciens' },
        { to: '/admin/tickets', label: 'Tickets' },
        { to: '/admin/assignment', label: 'Assignation' },
        { to: '/admin/sla', label: 'SLA & catégories' },
        { to: '/admin/reports', label: 'Rapports' },
        { to: '/admin/docs', label: 'Documentation' },
        { to: '/admin/audit', label: "Journal d'audit" },
        ...COMMON,
      ]
    case 'MANAGER':
      return [
        { to: '/manager', label: 'Analytique', end: true },
        { to: '/manager/departments', label: 'Départements' },
        { to: '/manager/technicians', label: 'Techniciens' },
        { to: '/manager/sla', label: 'Rapport SLA' },
        { to: '/manager/tickets', label: 'Tickets' },
        { to: '/manager/docs', label: 'Documentation' },
        ...COMMON,
      ]
    case 'TECHNICIAN':
      return [
        { to: '/technician', label: 'Tableau de bord', end: true },
        { to: '/technician/tickets', label: 'Tickets assignés' },
        { to: '/technician/interventions', label: 'Interventions' },
        { to: '/technician/reports', label: 'Rapports' },
        { to: '/technician/ai', label: 'Recommandations IA' },
        { to: '/technician/docs', label: 'Documentation' },
        ...COMMON,
      ]
    default:
      return [
        { to: '/employee', label: 'Tableau de bord', end: true },
        { to: '/employee/tickets/new', label: 'Nouveau ticket' },
        { to: '/employee/tickets', label: 'Mes tickets' },
        ...COMMON,
      ]
  }
}
