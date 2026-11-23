import { clean } from './clean'
import { http } from './http'
import type { Intervention, InterventionStatus, Page } from './types'

export interface InterventionQuery { ticketId?: number; status?: InterventionStatus; technicianId?: number; page?: number; size?: number }

export const interventionsApi = {
  list: (params: InterventionQuery) => http.get<Page<Intervention>>('/interventions', { params: clean(params) }).then((r) => r.data),
  get: (id: number) => http.get<Intervention>(`/interventions/${id}`).then((r) => r.data),
  create: (ticketId: number, description: string) =>
    http.post<Intervention>('/interventions', { ticketId, description }).then((r) => r.data),
  update: (id: number, description: string, comments: string) =>
    http.put<Intervention>(`/interventions/${id}`, { description, comments }).then((r) => r.data),
  start: (id: number) => http.post<Intervention>(`/interventions/${id}/start`).then((r) => r.data),
  addAction: (id: number, description: string) =>
    http.post<Intervention>(`/interventions/${id}/actions`, { description }).then((r) => r.data),
  complete: (id: number, resolutionReport: string, comments?: string) =>
    http.post<Intervention>(`/interventions/${id}/complete`, { resolutionReport, comments }).then((r) => r.data),
  cancel: (id: number, reason: string) => http.post<Intervention>(`/interventions/${id}/cancel`, { reason }).then((r) => r.data),
}
