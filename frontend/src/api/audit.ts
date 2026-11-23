import { clean } from './clean'
import { http } from './http'
import type { AuditEvent, Page } from './types'

export interface AuditQuery { eventType?: string; entityType?: string; entityId?: string; actorId?: number; from?: string; to?: string; page?: number; size?: number }

export const auditApi = {
  list: (params: AuditQuery) => http.get<Page<AuditEvent>>('/audit-logs', { params: clean(params) }).then((r) => r.data),
}
