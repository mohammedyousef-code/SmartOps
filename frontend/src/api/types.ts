export type Role = 'ADMIN' | 'EMPLOYEE' | 'TECHNICIAN' | 'MANAGER'
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export type TicketStatus = 'OPEN' | 'ASSIGNED' | 'IN_PROGRESS' | 'PENDING' | 'RESOLVED' | 'CLOSED' | 'REOPENED'
export type TicketAction = 'ACCEPT' | 'REJECT' | 'HOLD' | 'RESUME' | 'RESOLVE' | 'CONFIRM' | 'REOPEN' | 'CANCEL'
export type InterventionStatus = 'PLANNED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED'
export type Availability = 'AVAILABLE' | 'BUSY' | 'OFF_DUTY'

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface UserSummary {
  id: number
  email: string
  firstName: string
  lastName: string
  role: Role
  departmentId: number | null
}

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: UserSummary
}

export interface UserResponse extends UserSummary {
  departmentName: string | null
  active: boolean
  createdAt: string
}

export interface Department { id: number; name: string; description: string | null }
export interface Skill { id: number; code: string; label: string }

export interface Technician {
  userId: number
  email: string
  firstName: string
  lastName: string
  departmentId: number | null
  availability: Availability
  maxConcurrentTickets: number
  skills: string[]
}

export interface Category { id: number; code: string; name: string; requiredSkillCode: string | null; active: boolean }

export interface Ticket {
  id: number
  reference: string
  title: string
  description: string
  category: Category
  departmentId: number | null
  priority: Priority
  status: TicketStatus
  createdBy: number
  createdByEmail: string
  assignedTo: number | null
  estimatedResolutionMinutes: number | null
  resolutionDetails: string | null
  slaResponseDue: string
  slaResolutionDue: string
  slaPaused: boolean
  slaBreached: boolean
  firstResponseAt: string | null
  resolvedAt: string | null
  closedAt: string | null
  reopenCount: number
  createdAt: string
  updatedAt: string
}

export interface HistoryEntry {
  id: number
  fromStatus: TicketStatus | null
  toStatus: TicketStatus
  changedBy: number | null
  reason: string | null
  changedAt: string
}

export interface TicketComment { id: number; ticketId: number; authorId: number; authorEmail: string; content: string; createdAt: string }
export interface Attachment { id: number; ticketId: number; filename: string; contentType: string; sizeBytes: number; uploadedBy: number; createdAt: string }

export interface Candidate {
  technicianId: number
  email: string
  firstName: string
  lastName: string
  availability: Availability
  activeTickets: number
  maxConcurrentTickets: number
  score: number
  matchesRequiredSkill: boolean
  reasons: string[]
}

export interface SlaPolicy { priority: Priority; responseMinutes: number; resolutionMinutes: number; warningThresholdPct: number }

export interface Stats {
  total: number
  open: number
  activeCritical: number
  resolved: number
  byStatus: Record<string, number>
  byPriority: Record<string, number>
  byCategory: Record<string, number>
  byDepartment: Record<string, number>
  activeByTechnician: Record<string, number>
  averageResolutionMinutes: number | null
  slaComplianceRate: number | null
}

export interface AppNotification {
  id: number
  type: string
  title: string
  body: string
  ticketId: number | null
  read: boolean
  createdAt: string
  readAt: string | null
}

export interface DeliveryFailure { id: number; recipientEmail: string; title: string; attempts: number; lastError: string | null; createdAt: string }

export interface AuditEvent {
  id: number
  eventId: string
  eventType: string
  routingKey: string | null
  producer: string | null
  actorId: number | null
  entityType: string
  entityId: string | null
  correlationId: string | null
  payload: unknown
  occurredAt: string
  recordedAt: string
}

export interface InterventionAction { id: number; description: string; performedBy: number; performedAt: string }

export interface Intervention {
  id: number
  ticketId: number
  ticketReference: string | null
  technicianId: number
  technicianEmail: string
  description: string
  status: InterventionStatus
  startedAt: string | null
  endedAt: string | null
  durationMinutes: number | null
  resolutionReport: string | null
  comments: string | null
  actions: InterventionAction[] | null
  createdAt: string
  updatedAt: string
}

// Contrat attendu du service IA (Phase 6)
export interface AiAnalysis {
  category?: string
  priority?: Priority
  summary?: string
  possibleCauses?: string[]
  similarTickets?: { id: number; reference: string; title: string }[]
  recommendedDocs?: { documentId: number; filename: string; page?: number }[]
  source?: 'LLM' | 'FALLBACK'
}
export interface RagSource { documentId: number; filename: string; page?: number; excerpt?: string }
export interface RagAnswer { answer: string; sufficient: boolean; sources: RagSource[] }
export interface DocumentInfo { id: number; filename: string; sizeBytes: number; status: string; chunkCount: number; error?: string | null; createdAt: string }

export type AiSuggestionStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'IGNORED'
export interface AiSuggestion {
  id: number
  ticketId: number
  categoryCode: string | null
  priority: Priority | null
  summary: string | null
  similarTicketIds: number[]
  source: string
  status: AiSuggestionStatus
  createdAt: string
}
/** Réponse de POST /ai/classify (format snake_case du cahier des charges). */
export interface ClassifyResult {
  category: string
  priority: Priority
  incident_type: string
  department: string
  required_skills: string[]
  source: 'LLM' | 'FALLBACK'
}
