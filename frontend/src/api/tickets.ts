import { isAxiosError } from 'axios'
import { clean } from './clean'
import { http } from './http'
import type {
  AiSuggestion, Attachment, Candidate, Category, HistoryEntry, Page, Priority, SlaPolicy, Stats, Ticket, TicketAction,
  TicketComment, TicketStatus,
} from './types'

export interface TicketQuery {
  status?: TicketStatus; priority?: Priority; categoryId?: number; departmentId?: number
  assignedTo?: number; createdBy?: number; q?: string; page?: number; size?: number
}
export interface CreateTicketBody { title: string; description: string; categoryId: number; departmentId?: number | null; priority?: Priority }
export interface ActionBody { action: TicketAction; reason?: string; resolutionDetails?: string }

export const ticketsApi = {
  list: (params: TicketQuery) => http.get<Page<Ticket>>('/tickets', { params: clean(params) }).then((r) => r.data),
  get: (id: number) => http.get<Ticket>(`/tickets/${id}`).then((r) => r.data),
  create: (body: CreateTicketBody) => http.post<Ticket>('/tickets', body).then((r) => r.data),
  history: (id: number) => http.get<HistoryEntry[]>(`/tickets/${id}/history`).then((r) => r.data),
  classify: (id: number, body: { categoryId?: number; priority?: Priority; departmentId?: number }) =>
    http.patch<Ticket>(`/tickets/${id}/classification`, body).then((r) => r.data),
  estimate: (id: number, minutes: number) => http.put<Ticket>(`/tickets/${id}/estimate`, { minutes }).then((r) => r.data),
  assign: (id: number, technicianId: number) => http.post<Ticket>(`/tickets/${id}/assign`, { technicianId }).then((r) => r.data),
  candidates: (id: number) => http.get<Candidate[]>(`/tickets/${id}/assignment-candidates`).then((r) => r.data),
  /** Suggestion de l'IA pour ce ticket ; null tant qu'aucune analyse n'est arrivée (404). */
  aiSuggestion: (id: number) =>
    http.get<AiSuggestion>(`/tickets/${id}/ai-suggestion`).then((r) => r.data).catch((e: unknown) => {
      if (isAxiosError(e) && e.response?.status === 404) return null
      throw e
    }),
  acceptAiSuggestion: (id: number) => http.post<Ticket>(`/tickets/${id}/ai-suggestion/accept`).then((r) => r.data),
  rejectAiSuggestion: (id: number) => http.post(`/tickets/${id}/ai-suggestion/reject`).then(() => undefined),
  action: (id: number, body: ActionBody) => http.post<Ticket>(`/tickets/${id}/actions`, body).then((r) => r.data),

  comments: (id: number) => http.get<TicketComment[]>(`/tickets/${id}/comments`).then((r) => r.data),
  addComment: (id: number, content: string) => http.post<TicketComment>(`/tickets/${id}/comments`, { content }).then((r) => r.data),

  attachments: (id: number) => http.get<Attachment[]>(`/tickets/${id}/attachments`).then((r) => r.data),
  upload: (id: number, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return http.post<Attachment>(`/tickets/${id}/attachments`, form).then((r) => r.data)
  },
  /** Téléchargement authentifié : on récupère le fichier en blob avec le JWT. */
  download: (ticketId: number, attachmentId: number) =>
    http.get<Blob>(`/tickets/${ticketId}/attachments/${attachmentId}/download`, { responseType: 'blob' }).then((r) => r.data),
}

export const categoriesApi = {
  list: () => http.get<Category[]>('/categories').then((r) => r.data),
  create: (body: { code: string; name: string; requiredSkillCode?: string | null; active?: boolean }) =>
    http.post<Category>('/categories', body).then((r) => r.data),
  update: (id: number, body: { code: string; name: string; requiredSkillCode?: string | null; active?: boolean }) =>
    http.put<Category>(`/categories/${id}`, body).then((r) => r.data),
}

export const slaApi = {
  list: () => http.get<SlaPolicy[]>('/sla-policies').then((r) => r.data),
  update: (priority: Priority, body: Omit<SlaPolicy, 'priority'>) =>
    http.put<SlaPolicy>(`/sla-policies/${priority}`, body).then((r) => r.data),
}

export const statsApi = {
  overview: () => http.get<Stats>('/stats/overview').then((r) => r.data),
}
