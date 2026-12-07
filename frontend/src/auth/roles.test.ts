import { describe, expect, it } from 'vitest'
import type { Role } from '../api/types'
import { homePathFor, navFor } from './roles'

describe('homePathFor', () => {
  it('maps every role to its own home', () => {
    expect(homePathFor('ADMIN')).toBe('/admin')
    expect(homePathFor('MANAGER')).toBe('/manager')
    expect(homePathFor('TECHNICIAN')).toBe('/technician')
    expect(homePathFor('EMPLOYEE')).toBe('/employee')
  })
})

describe('navFor', () => {
  const roles: Role[] = ['ADMIN', 'MANAGER', 'TECHNICIAN', 'EMPLOYEE']
  it('always includes notifications and profile', () => {
    for (const role of roles) {
      const paths = navFor(role).map((i) => i.to)
      expect(paths).toContain('/notifications')
      expect(paths).toContain('/profile')
    }
  })
  it('only exposes pages of the role itself (plus shared ones)', () => {
    const shared = ['/notifications', '/profile']
    for (const [role, prefix] of [['ADMIN', '/admin'], ['MANAGER', '/manager'], ['TECHNICIAN', '/technician'], ['EMPLOYEE', '/employee']] as const) {
      for (const item of navFor(role)) {
        expect(shared.includes(item.to) || item.to.startsWith(prefix)).toBe(true)
      }
    }
  })
  it('gives the administrator the audit log and the SLA settings', () => {
    const paths = navFor('ADMIN').map((i) => i.to)
    expect(paths).toContain('/admin/audit')
    expect(paths).toContain('/admin/sla')
    expect(paths).toContain('/admin/docs')
    expect(navFor('EMPLOYEE').map((i) => i.to)).not.toContain('/admin/audit')
  })

  it('gives documentation access to admins (upload), technicians and managers (read), not to employees', () => {
    expect(navFor('ADMIN').map((i) => i.to)).toContain('/admin/docs')
    expect(navFor('MANAGER').map((i) => i.to)).toContain('/manager/docs')
    expect(navFor('TECHNICIAN').map((i) => i.to)).toContain('/technician/docs')
    expect(navFor('EMPLOYEE').map((i) => i.to.includes('docs'))).not.toContain(true)
  })
})
