import { http } from './http'
import type { AiAnalysis, ClassifyResult, DocumentInfo, RagAnswer } from './types'

/** Contrat du service IA (livré en Phase 6). Tant qu'il est absent, la gateway répond 503 et l'interface se dégrade. */
export const aiApi = {
  classify: (text: string) => http.post<ClassifyResult>('/ai/classify', { text }).then((r) => r.data),
  analysis: (ticketId: number) => http.get<AiAnalysis>(`/ai/tickets/${ticketId}/analysis`).then((r) => r.data),
  ask: (question: string) => http.post<RagAnswer>('/ai/rag/query', { question }).then((r) => r.data),
  documents: () => http.get<DocumentInfo[]>('/documents').then((r) => r.data),
  deleteDocument: (id: number) => http.delete(`/documents/${id}`).then(() => undefined),
  uploadDocument: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return http.post<DocumentInfo>('/documents', form).then((r) => r.data)
  },
}
