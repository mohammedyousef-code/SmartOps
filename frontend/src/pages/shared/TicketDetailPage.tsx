import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChangeEvent, FormEvent, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { interventionsApi } from '../../api/interventions'
import { useCategories, useDepartments } from '../../api/hooks'
import { ticketsApi } from '../../api/tickets'
import type { Attachment, Priority, Ticket } from '../../api/types'
import { techniciansApi } from '../../api/users'
import { useAuth } from '../../auth/AuthContext'
import { InterventionBadge, PriorityBadge, SlaBadge, StatusBadge } from '../../components/badges'
import { useToast } from '../../components/Toast'
import {
  Badge, Button, Card, EmptyState, ErrorState, Field, Input, Modal, PageHeader, PageSpinner, Select, ServiceUnavailable, Textarea,
} from '../../components/ui'
import { getErrorMessage, isServiceUnavailable } from '../../lib/errors'
import { PRIORITY_LABELS, STATUS_LABELS, formatBytes, formatDateTime, formatDuration } from '../../lib/format'
import { ActionDef, availableActions, canAssign, canClassify, canCreateIntervention } from '../../lib/ticketActions'

export default function TicketDetailPage() {
  const { id } = useParams()
  const ticketId = Number(id)
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const navigate = useNavigate()

  const [pendingAction, setPendingAction] = useState<ActionDef | null>(null)
  const [assignOpen, setAssignOpen] = useState(false)
  const [classifyOpen, setClassifyOpen] = useState(false)
  const [interventionOpen, setInterventionOpen] = useState(false)

  const ticketQuery = useQuery({ queryKey: ['ticket', ticketId], queryFn: () => ticketsApi.get(ticketId), enabled: Number.isFinite(ticketId) })
  const staff = user?.role === 'ADMIN' || user?.role === 'MANAGER'
  const technicians = useQuery({ queryKey: ['technicians'], queryFn: () => techniciansApi.list(), enabled: staff })

  if (!user) return null
  if (ticketQuery.isLoading) return <PageSpinner />
  if (ticketQuery.isError || !ticketQuery.data) {
    return <ErrorState message={getErrorMessage(ticketQuery.error)} onRetry={() => void ticketQuery.refetch()} />
  }
  const ticket = ticketQuery.data
  const refreshAll = async () => {
    await queryClient.invalidateQueries({ queryKey: ['ticket', ticketId] })
    await queryClient.invalidateQueries({ queryKey: ['history', ticketId] })
    await queryClient.invalidateQueries({ queryKey: ['tickets'] })
    await queryClient.invalidateQueries({ queryKey: ['stats'] })
  }

  const actions = availableActions(ticket, user)
  const assignee = technicians.data?.find((t) => t.userId === ticket.assignedTo)
  const assigneeLabel = ticket.assignedTo === null
    ? 'Non assigné'
    : ticket.assignedTo === user.id ? 'Vous'
    : assignee ? `${assignee.firstName} ${assignee.lastName}` : `Technicien #${ticket.assignedTo}`
  const canContribute = ticket.status !== 'CLOSED' && (user.role === 'ADMIN' || ticket.createdBy === user.id || ticket.assignedTo === user.id)
  const finished = ticket.status === 'RESOLVED' || ticket.status === 'CLOSED'

  return (
    <div className="space-y-6">
      <PageHeader
        title={`${ticket.reference} — ${ticket.title}`}
        subtitle={`Créé le ${formatDateTime(ticket.createdAt)} par ${ticket.createdByEmail}`}
        actions={
          <>
            {actions.map((a) => (
              <Button key={a.action} variant={a.variant} onClick={() => setPendingAction(a)}>{a.label}</Button>
            ))}
            {canAssign(ticket, user.role) && <Button variant="secondary" onClick={() => setAssignOpen(true)}>{ticket.assignedTo ? 'Réassigner' : 'Assigner'}</Button>}
            {canClassify(ticket, user.role) && <Button variant="secondary" onClick={() => setClassifyOpen(true)}>Modifier la classification</Button>}
            {canCreateIntervention(ticket, user) && <Button onClick={() => setInterventionOpen(true)}>Nouvelle intervention</Button>}
          </>
        }
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card title="Description">
            <p className="whitespace-pre-line text-sm text-slate-700">{ticket.description}</p>
            {ticket.resolutionDetails && (
              <div className="mt-4 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">
                <p className="font-medium">Résolution</p>
                <p className="mt-1 whitespace-pre-line">{ticket.resolutionDetails}</p>
              </div>
            )}
          </Card>
          <CommentsSection ticketId={ticketId} canWrite={canContribute} />
          <AttachmentsSection ticketId={ticketId} canUpload={canContribute} />
          {user.role !== 'EMPLOYEE' && <InterventionsSection ticketId={ticketId} />}
        </div>

        <div className="space-y-6">
          <Card title="Informations">
            <dl className="space-y-3 text-sm">
              <Row label="Statut"><StatusBadge status={ticket.status} /></Row>
              <Row label="Priorité"><PriorityBadge priority={ticket.priority} /></Row>
              <Row label="Catégorie">{ticket.category.name}</Row>
              <Row label="Technicien">{assigneeLabel}</Row>
              <Row label="Durée estimée">{formatDuration(ticket.estimatedResolutionMinutes)}</Row>
              {ticket.reopenCount > 0 && <Row label="Réouvertures">{ticket.reopenCount}</Row>}
            </dl>
            {(user.role === 'ADMIN' || ticket.assignedTo === user.id) && ticket.status !== 'CLOSED' && (
              <EstimateForm ticketId={ticketId} current={ticket.estimatedResolutionMinutes} onSaved={refreshAll} />
            )}
          </Card>
          <Card title="SLA">
            <dl className="space-y-3 text-sm">
              <Row label="Réponse avant">{formatDateTime(ticket.slaResponseDue)}</Row>
              <Row label="Première réponse">{formatDateTime(ticket.firstResponseAt)}</Row>
              <Row label="Résolution avant">{formatDateTime(ticket.slaResolutionDue)}</Row>
              <Row label="Échéance"><SlaBadge dueIso={ticket.slaResolutionDue} paused={ticket.slaPaused} finished={finished} /></Row>
              {ticket.slaBreached && <p role="alert" className="rounded bg-red-50 p-2 text-xs text-red-700">SLA dépassé — escalade déclenchée.</p>}
            </dl>
          </Card>
          {(user.role === 'ADMIN' || user.role === 'MANAGER' || ticket.assignedTo === user.id) && (
            <AiSuggestionCard ticketId={ticketId} canDecide={user.role === 'ADMIN'} onDone={refreshAll} />
          )}
          <HistorySection ticketId={ticketId} />
        </div>
      </div>

      {pendingAction && (
        <ActionDialog ticketId={ticketId} def={pendingAction} onClose={() => setPendingAction(null)} onDone={refreshAll} />
      )}
      {assignOpen && <AssignDialog ticket={ticket} onClose={() => setAssignOpen(false)} onDone={refreshAll} />}
      {classifyOpen && <ClassifyDialog ticket={ticket} onClose={() => setClassifyOpen(false)} onDone={refreshAll} />}
      {interventionOpen && (
        <NewInterventionDialog
          ticketId={ticketId}
          onClose={() => setInterventionOpen(false)}
          onCreated={(interventionId) => {
            toast.success('Intervention créée')
            navigate(`/interventions/${interventionId}`)
          }}
        />
      )}
    </div>
  )
}

function Row({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex items-center justify-between gap-3">
      <dt className="text-slate-500">{label}</dt>
      <dd className="text-right font-medium text-slate-900">{children}</dd>
    </div>
  )
}

/* ---------------- estimation ---------------- */
function EstimateForm({ ticketId, current, onSaved }: { ticketId: number; current: number | null; onSaved: () => Promise<void> }) {
  const toast = useToast()
  const [value, setValue] = useState(current ? String(current) : '')
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: (minutes: number) => ticketsApi.estimate(ticketId, minutes),
    onSuccess: async () => { toast.success('Estimation enregistrée'); await onSaved() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    const minutes = Number(value)
    if (!Number.isInteger(minutes) || minutes < 1 || minutes > 100000) {
      setError('Saisissez un nombre de minutes entre 1 et 100000')
      return
    }
    setError(null)
    mutation.mutate(minutes)
  }

  return (
    <form onSubmit={submit} className="mt-4 border-t border-slate-100 pt-4" noValidate>
      <Field label="Estimer la résolution (minutes)" htmlFor="estimate" error={error}>
        <div className="flex gap-2">
          <Input id="estimate" inputMode="numeric" value={value} onChange={(e) => setValue(e.target.value)} />
          <Button type="submit" variant="secondary" loading={mutation.isPending}>OK</Button>
        </div>
      </Field>
    </form>
  )
}

/* ---------------- actions du cycle de vie ---------------- */
function ActionDialog({ ticketId, def, onClose, onDone }: { ticketId: number; def: ActionDef; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const [text, setText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => ticketsApi.action(ticketId, {
      action: def.action,
      reason: def.input === 'reason' ? text.trim() : undefined,
      resolutionDetails: def.input === 'details' ? text.trim() : undefined,
    }),
    onSuccess: async () => { toast.success(`Action « ${def.label} » effectuée`); await onDone(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })

  function submit() {
    if (def.input !== 'none' && !text.trim()) {
      setError(def.input === 'details' ? 'Les détails de résolution sont obligatoires' : 'Un motif est obligatoire')
      return
    }
    setError(null)
    mutation.mutate()
  }

  return (
    <Modal
      open
      title={def.label}
      onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button variant={def.variant === 'danger' ? 'danger' : 'primary'} loading={mutation.isPending} onClick={submit}>Confirmer</Button></>}
    >
      {def.input === 'none'
        ? <p className="text-sm text-slate-600">Confirmez-vous l'action « {def.label} » ?</p>
        : (
          <Field label={def.input === 'details' ? 'Détails de la résolution' : 'Motif'} htmlFor="action-text" error={error}>
            <Textarea id="action-text" value={text} onChange={(e) => setText(e.target.value)} />
          </Field>
        )}
      {def.input === 'none' && error && <p role="alert" className="mt-3 text-sm text-red-600">{error}</p>}
    </Modal>
  )
}

/* ---------------- assignation ---------------- */
export function AssignDialog({ ticket, onClose, onDone }: { ticket: Ticket; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const [selected, setSelected] = useState<number | null>(ticket.assignedTo)
  const candidates = useQuery({ queryKey: ['candidates', ticket.id], queryFn: () => ticketsApi.candidates(ticket.id), retry: false })
  const mutation = useMutation({
    mutationFn: () => ticketsApi.assign(ticket.id, selected as number),
    onSuccess: async () => { toast.success('Ticket assigné'); await onDone(); onClose() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  return (
    <Modal
      open wide title="Assigner à un technicien" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button disabled={selected === null} loading={mutation.isPending} onClick={() => mutation.mutate()}>Assigner</Button></>}
    >
      <p className="mb-3 text-sm text-slate-500">Classement suggéré selon la compétence requise, le département, la disponibilité et la charge. Vous décidez.</p>
      {candidates.isLoading && <PageSpinner />}
      {candidates.isError && (isServiceUnavailable(candidates.error)
        ? <ServiceUnavailable service="Le service utilisateurs" />
        : <ErrorState message={getErrorMessage(candidates.error)} />)}
      {candidates.data?.length === 0 && <EmptyState title="Aucun technicien disponible" />}
      <ul className="space-y-2">
        {candidates.data?.map((c, index) => (
          <li key={c.technicianId}>
            <label className="flex cursor-pointer items-start gap-3 rounded-lg p-3 ring-1 ring-slate-200 hover:bg-slate-50 has-[:checked]:bg-brand-50 has-[:checked]:ring-brand-500">
              <input type="radio" name="technician" className="mt-1" checked={selected === c.technicianId} onChange={() => setSelected(c.technicianId)} />
              <span className="flex-1 text-sm">
                <span className="font-medium text-slate-900">{c.firstName} {c.lastName}</span>
                {index === 0 && <span className="ml-2 rounded bg-emerald-100 px-1.5 py-0.5 text-xs text-emerald-800">Suggestion</span>}
                <span className="ml-2 text-xs text-slate-500">{c.email}</span>
                <span className="mt-1 block text-xs text-slate-500">Score {c.score} · charge {c.activeTickets}/{c.maxConcurrentTickets} · {c.reasons.join(' · ')}</span>
              </span>
            </label>
          </li>
        ))}
      </ul>
    </Modal>
  )
}

/* ---------------- classification ---------------- */
function ClassifyDialog({ ticket, onClose, onDone }: { ticket: Ticket; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const categories = useCategories()
  const departments = useDepartments()
  const [categoryId, setCategoryId] = useState(String(ticket.category.id))
  const [priority, setPriority] = useState<Priority>(ticket.priority)
  const [departmentId, setDepartmentId] = useState(ticket.departmentId ? String(ticket.departmentId) : '')
  const mutation = useMutation({
    mutationFn: () => ticketsApi.classify(ticket.id, {
      categoryId: Number(categoryId) !== ticket.category.id ? Number(categoryId) : undefined,
      priority: priority !== ticket.priority ? priority : undefined,
      departmentId: departmentId && Number(departmentId) !== ticket.departmentId ? Number(departmentId) : undefined,
    }),
    onSuccess: async () => { toast.success('Classification mise à jour'); await onDone(); onClose() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  return (
    <Modal open title="Modifier la classification" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button loading={mutation.isPending} onClick={() => mutation.mutate()}>Enregistrer</Button></>}>
      <div className="space-y-4">
        <Field label="Catégorie" htmlFor="cl-cat">
          <Select id="cl-cat" value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
            {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </Select>
        </Field>
        <Field label="Priorité (recalcule le SLA)" htmlFor="cl-prio">
          <Select id="cl-prio" value={priority} onChange={(e) => setPriority(e.target.value as Priority)}>
            {(Object.keys(PRIORITY_LABELS) as Priority[]).map((p) => <option key={p} value={p}>{PRIORITY_LABELS[p]}</option>)}
          </Select>
        </Field>
        <Field label="Département" htmlFor="cl-dept">
          <Select id="cl-dept" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
            <option value="">—</option>
            {departments.data?.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </Select>
        </Field>
      </div>
    </Modal>
  )
}

/* ---------------- nouvelle intervention ---------------- */
function NewInterventionDialog({ ticketId, onClose, onCreated }: { ticketId: number; onClose: () => void; onCreated: (id: number) => void }) {
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => interventionsApi.create(ticketId, description.trim()),
    onSuccess: (created) => onCreated(created.id),
    onError: (e) => setError(getErrorMessage(e)),
  })
  function submit() {
    if (!description.trim()) { setError('La description est obligatoire'); return }
    setError(null)
    mutation.mutate()
  }
  return (
    <Modal open title="Nouvelle intervention" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button loading={mutation.isPending} onClick={submit}>Créer</Button></>}>
      <Field label="Description de l'intervention prévue" htmlFor="intervention-desc" error={error}>
        <Textarea id="intervention-desc" value={description} onChange={(e) => setDescription(e.target.value)} />
      </Field>
    </Modal>
  )
}

/* ---------------- commentaires ---------------- */
function CommentsSection({ ticketId, canWrite }: { ticketId: number; canWrite: boolean }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [content, setContent] = useState('')
  const comments = useQuery({ queryKey: ['comments', ticketId], queryFn: () => ticketsApi.comments(ticketId), refetchInterval: 20_000 })
  const add = useMutation({
    mutationFn: () => ticketsApi.addComment(ticketId, content.trim()),
    onSuccess: async () => { setContent(''); await queryClient.invalidateQueries({ queryKey: ['comments', ticketId] }) },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  return (
    <Card title={`Conversation${comments.data ? ` (${comments.data.length})` : ''}`}>
      {comments.isLoading && <PageSpinner />}
      {comments.isError && <ErrorState message={getErrorMessage(comments.error)} />}
      {comments.data?.length === 0 && <p className="text-sm text-slate-500">Aucun commentaire pour le moment.</p>}
      <ul className="space-y-3">
        {comments.data?.map((c) => (
          <li key={c.id} className={c.authorId === 0 ? 'rounded-lg bg-slate-50 p-3 ring-1 ring-slate-200' : 'rounded-lg p-3 ring-1 ring-slate-200'}>
            <p className="text-xs text-slate-500">
              <span className="font-medium text-slate-700">{c.authorId === 0 ? 'Système' : c.authorEmail}</span> · {formatDateTime(c.createdAt)}
            </p>
            <p className="mt-1 whitespace-pre-line text-sm text-slate-800">{c.content}</p>
          </li>
        ))}
      </ul>
      {canWrite && (
        <form className="mt-4 space-y-2" onSubmit={(e) => { e.preventDefault(); if (content.trim()) add.mutate() }}>
          <Textarea aria-label="Nouveau commentaire" placeholder="Écrire un commentaire…" rows={3} value={content} onChange={(e) => setContent(e.target.value)} />
          <Button type="submit" loading={add.isPending} disabled={!content.trim()}>Publier</Button>
        </form>
      )}
    </Card>
  )
}

/* ---------------- pièces jointes ---------------- */
const MAX_FILE_BYTES = 10 * 1024 * 1024

function AttachmentsSection({ ticketId, canUpload }: { ticketId: number; canUpload: boolean }) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const attachments = useQuery({ queryKey: ['attachments', ticketId], queryFn: () => ticketsApi.attachments(ticketId) })
  const upload = useMutation({
    mutationFn: (file: File) => ticketsApi.upload(ticketId, file),
    onSuccess: async () => { toast.success('Fichier ajouté'); await queryClient.invalidateQueries({ queryKey: ['attachments', ticketId] }) },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  function onFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (file.size > MAX_FILE_BYTES) { toast.error('Le fichier dépasse 10 Mo'); return }
    upload.mutate(file)
  }

  async function download(attachment: Attachment) {
    try {
      const blob = await ticketsApi.download(ticketId, attachment.id)
      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = attachment.filename
      link.click()
      URL.revokeObjectURL(url)
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  return (
    <Card title="Pièces jointes">
      {attachments.isLoading && <PageSpinner />}
      {attachments.data?.length === 0 && <p className="text-sm text-slate-500">Aucune pièce jointe.</p>}
      <ul className="divide-y divide-slate-100">
        {attachments.data?.map((a) => (
          <li key={a.id} className="flex items-center justify-between gap-3 py-2 text-sm">
            <span className="truncate">{a.filename} <span className="text-xs text-slate-400">({formatBytes(a.sizeBytes)})</span></span>
            <Button variant="ghost" small onClick={() => void download(a)}>Télécharger</Button>
          </li>
        ))}
      </ul>
      {canUpload && (
        <div className="mt-3">
          <label className="inline-flex cursor-pointer items-center rounded-lg bg-white px-3 py-1.5 text-xs font-medium text-slate-700 shadow-sm ring-1 ring-slate-300 hover:bg-slate-50">
            {upload.isPending ? 'Envoi…' : 'Ajouter un fichier'}
            <input type="file" className="sr-only" accept=".png,.jpg,.jpeg,.gif,.pdf,.txt,.log" onChange={onFile} disabled={upload.isPending} />
          </label>
          <p className="mt-1 text-xs text-slate-400">png, jpg, gif, pdf, txt, log — 10 Mo maximum</p>
        </div>
      )}
    </Card>
  )
}

/* ---------------- historique ---------------- */
function HistorySection({ ticketId }: { ticketId: number }) {
  const history = useQuery({ queryKey: ['history', ticketId], queryFn: () => ticketsApi.history(ticketId) })
  return (
    <Card title="Historique">
      {history.isLoading && <PageSpinner />}
      <ol className="space-y-3 border-l-2 border-slate-200 pl-4">
        {history.data?.map((h) => (
          <li key={h.id} className="text-sm">
            <p className="font-medium text-slate-900">
              {h.fromStatus ? `${STATUS_LABELS[h.fromStatus]} → ` : ''}{STATUS_LABELS[h.toStatus]}
            </p>
            {h.reason && <p className="text-slate-600">{h.reason}</p>}
            <p className="text-xs text-slate-400">{formatDateTime(h.changedAt)}{h.changedBy === null ? ' · Système' : ''}</p>
          </li>
        ))}
      </ol>
    </Card>
  )
}

/* ---------------- interventions du ticket ---------------- */
function InterventionsSection({ ticketId }: { ticketId: number }) {
  const list = useQuery({ queryKey: ['interventions', 'ticket', ticketId], queryFn: () => interventionsApi.list({ ticketId, size: 50 }), retry: false })
  return (
    <Card title="Interventions">
      {list.isLoading && <PageSpinner />}
      {list.isError && (isServiceUnavailable(list.error)
        ? <ServiceUnavailable service="Le service des interventions" />
        : <p className="text-sm text-slate-500">Interventions non accessibles avec votre rôle.</p>)}
      {list.data?.content.length === 0 && <p className="text-sm text-slate-500">Aucune intervention.</p>}
      <ul className="divide-y divide-slate-100">
        {list.data?.content.map((i) => (
          <li key={i.id} className="flex items-center justify-between gap-3 py-2 text-sm">
            <Link className="text-brand-600 hover:underline" to={`/interventions/${i.id}`}>Intervention n°{i.id}</Link>
            <span className="truncate text-slate-500">{i.technicianEmail}</span>
            <InterventionBadge status={i.status} />
          </li>
        ))}
      </ul>
    </Card>
  )
}

/* ---------------- suggestion de l'IA ---------------- */
const SUGGESTION_STATUS: Record<string, string> = { ACCEPTED: 'Appliquée', REJECTED: 'Ignorée', IGNORED: 'Obsolète' }

function AiSuggestionCard({ ticketId, canDecide, onDone }: { ticketId: number; canDecide: boolean; onDone: () => Promise<void> }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const categories = useCategories()
  const query = useQuery({ queryKey: ['ai-suggestion', ticketId], queryFn: () => ticketsApi.aiSuggestion(ticketId), retry: false })
  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: ['ai-suggestion', ticketId] })
    await onDone()
  }
  const accept = useMutation({
    mutationFn: () => ticketsApi.acceptAiSuggestion(ticketId),
    onSuccess: async () => { toast.success('Suggestion appliquée'); await refresh() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })
  const reject = useMutation({
    mutationFn: () => ticketsApi.rejectAiSuggestion(ticketId),
    onSuccess: async () => { toast.success('Suggestion ignorée'); await refresh() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  // Pas d'analyse (service IA absent ou analyse pas encore arrivée) : la carte n'apparaît simplement pas
  if (!query.data) return null
  const s = query.data
  const categoryName = categories.data?.find((c) => c.code === s.categoryCode)?.name ?? s.categoryCode
  return (
    <Card title="Suggestion de l'IA" actions={s.status !== 'PENDING' ? <Badge className="bg-slate-100 text-slate-600">{SUGGESTION_STATUS[s.status]}</Badge> : undefined}>
      <dl className="space-y-2 text-sm">
        {categoryName && <div className="flex justify-between gap-3"><dt className="text-slate-500">Catégorie</dt><dd className="font-medium">{categoryName}</dd></div>}
        {s.priority && <div className="flex justify-between gap-3"><dt className="text-slate-500">Priorité</dt><dd className="font-medium">{PRIORITY_LABELS[s.priority]}</dd></div>}
        <div className="flex justify-between gap-3"><dt className="text-slate-500">Origine</dt><dd>{s.source === 'LLM' ? 'Modèle de langage' : 'Règles automatiques'}</dd></div>
      </dl>
      {s.summary && <p className="mt-3 rounded bg-slate-50 p-2 text-sm text-slate-700">{s.summary}</p>}
      {s.similarTicketIds.length > 0 && (
        <p className="mt-3 text-xs text-slate-500">
          Tickets similaires : {s.similarTicketIds.map((id, index) => (
            <span key={id}>{index > 0 && ', '}<Link className="text-brand-600 hover:underline" to={`/tickets/${id}`}>#{id}</Link></span>
          ))}
        </p>
      )}
      <p className="mt-3 text-xs text-slate-400">Suggestion automatique à vérifier : elle n'est jamais appliquée sans la décision d'un administrateur.</p>
      {canDecide && s.status === 'PENDING' && (
        <div className="mt-3 flex gap-2">
          <Button small loading={accept.isPending} onClick={() => accept.mutate()}>Appliquer la suggestion</Button>
          <Button small variant="secondary" loading={reject.isPending} onClick={() => reject.mutate()}>Ignorer</Button>
        </div>
      )}
    </Card>
  )
}
