import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { interventionsApi } from '../../api/interventions'
import { useAuth } from '../../auth/AuthContext'
import { InterventionBadge } from '../../components/badges'
import { useToast } from '../../components/Toast'
import { Button, Card, ErrorState, Field, Modal, PageHeader, PageSpinner, Textarea } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { formatDateTime, formatDuration } from '../../lib/format'

type Dialog = null | 'complete' | 'cancel' | 'edit'

export default function InterventionDetailPage() {
  const { id } = useParams()
  const interventionId = Number(id)
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [dialog, setDialog] = useState<Dialog>(null)
  const [action, setAction] = useState('')

  const query = useQuery({ queryKey: ['intervention', interventionId], queryFn: () => interventionsApi.get(interventionId), enabled: Number.isFinite(interventionId) })
  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: ['intervention', interventionId] })
    await queryClient.invalidateQueries({ queryKey: ['interventions'] })
    await queryClient.invalidateQueries({ queryKey: ['ticket'] })
  }

  const start = useMutation({ mutationFn: () => interventionsApi.start(interventionId), onSuccess: async () => { toast.success('Intervention démarrée'); await refresh() }, onError: (e) => toast.error(getErrorMessage(e)) })
  const addAction = useMutation({
    mutationFn: () => interventionsApi.addAction(interventionId, action.trim()),
    onSuccess: async () => { setAction(''); await refresh() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  if (!user) return null
  if (query.isLoading) return <PageSpinner />
  if (query.isError || !query.data) return <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />
  const i = query.data
  const isOwner = i.technicianId === user.id
  const canManage = isOwner || user.role === 'ADMIN'
  const open = i.status === 'PLANNED' || i.status === 'IN_PROGRESS'

  return (
    <div className="space-y-6">
      <PageHeader
        title={`Intervention n°${i.id}`}
        subtitle={`Ticket ${i.ticketReference ?? `#${i.ticketId}`} · ${i.technicianEmail}`}
        actions={
          <>
            <Link to={`/tickets/${i.ticketId}`}><Button variant="secondary">Voir le ticket</Button></Link>
            {open && canManage && <Button variant="secondary" onClick={() => setDialog('edit')}>Modifier</Button>}
            {i.status === 'PLANNED' && isOwner && <Button loading={start.isPending} onClick={() => start.mutate()}>Démarrer</Button>}
            {i.status === 'IN_PROGRESS' && isOwner && <Button onClick={() => setDialog('complete')}>Terminer</Button>}
            {open && canManage && <Button variant="danger" onClick={() => setDialog('cancel')}>Annuler</Button>}
          </>
        }
      />

      <div className="grid gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          <Card title="Description">
            <p className="whitespace-pre-line text-sm text-slate-700">{i.description}</p>
            {i.comments && <p className="mt-3 whitespace-pre-line rounded bg-slate-50 p-3 text-sm text-slate-600">{i.comments}</p>}
          </Card>

          <Card title={`Actions réalisées (${i.actions?.length ?? 0})`}>
            {i.actions?.length === 0 && <p className="text-sm text-slate-500">Aucune action enregistrée.</p>}
            <ol className="space-y-3 border-l-2 border-slate-200 pl-4">
              {i.actions?.map((a) => (
                <li key={a.id} className="text-sm">
                  <p className="text-slate-800">{a.description}</p>
                  <p className="text-xs text-slate-400">{formatDateTime(a.performedAt)}</p>
                </li>
              ))}
            </ol>
            {i.status === 'IN_PROGRESS' && isOwner && (
              <form className="mt-4 space-y-2" onSubmit={(e) => { e.preventDefault(); if (action.trim()) addAction.mutate() }}>
                <Textarea aria-label="Nouvelle action" rows={2} placeholder="Ex. : redémarrage du point d'accès, test de connexion…" value={action} onChange={(e) => setAction(e.target.value)} />
                <Button type="submit" loading={addAction.isPending} disabled={!action.trim()}>Ajouter l'action</Button>
              </form>
            )}
          </Card>

          {i.resolutionReport && (
            <Card title="Rapport de résolution">
              <p className="whitespace-pre-line text-sm text-slate-700">{i.resolutionReport}</p>
            </Card>
          )}
        </div>

        <Card title="Suivi">
          <dl className="space-y-3 text-sm">
            <Line label="Statut"><InterventionBadge status={i.status} /></Line>
            <Line label="Créée le">{formatDateTime(i.createdAt)}</Line>
            <Line label="Début">{formatDateTime(i.startedAt)}</Line>
            <Line label="Fin">{formatDateTime(i.endedAt)}</Line>
            <Line label="Durée">{formatDuration(i.durationMinutes)}</Line>
          </dl>
        </Card>
      </div>

      {dialog === 'complete' && <CompleteDialog interventionId={interventionId} onClose={() => setDialog(null)} onDone={refresh} />}
      {dialog === 'cancel' && <CancelDialog interventionId={interventionId} onClose={() => setDialog(null)} onDone={refresh} />}
      {dialog === 'edit' && <EditDialog interventionId={interventionId} description={i.description} comments={i.comments ?? ''} onClose={() => setDialog(null)} onDone={refresh} />}
    </div>
  )
}

function Line({ label, children }: { label: string; children: React.ReactNode }) {
  return <div className="flex items-center justify-between gap-3"><dt className="text-slate-500">{label}</dt><dd className="text-right font-medium text-slate-900">{children}</dd></div>
}

function CompleteDialog({ interventionId, onClose, onDone }: { interventionId: number; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const [report, setReport] = useState('')
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => interventionsApi.complete(interventionId, report.trim()),
    onSuccess: async () => { toast.success('Intervention terminée'); await onDone(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })
  return (
    <Modal open title="Terminer l'intervention" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button loading={mutation.isPending} onClick={() => { if (!report.trim()) { setError('Le rapport de résolution est obligatoire'); return } setError(null); mutation.mutate() }}>Terminer</Button></>}>
      <Field label="Rapport de résolution" htmlFor="report" error={error}>
        <Textarea id="report" rows={6} value={report} onChange={(e) => setReport(e.target.value)} />
      </Field>
      <p className="mt-2 text-xs text-slate-500">Pensez ensuite à marquer le ticket comme résolu depuis sa page.</p>
    </Modal>
  )
}

function CancelDialog({ interventionId, onClose, onDone }: { interventionId: number; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const [reason, setReason] = useState('')
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => interventionsApi.cancel(interventionId, reason.trim()),
    onSuccess: async () => { toast.success('Intervention annulée'); await onDone(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })
  return (
    <Modal open title="Annuler l'intervention" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Retour</Button><Button variant="danger" loading={mutation.isPending} onClick={() => { if (!reason.trim()) { setError('Un motif est obligatoire'); return } setError(null); mutation.mutate() }}>Annuler l'intervention</Button></>}>
      <Field label="Motif" htmlFor="reason" error={error}><Textarea id="reason" rows={3} value={reason} onChange={(e) => setReason(e.target.value)} /></Field>
    </Modal>
  )
}

function EditDialog({ interventionId, description, comments, onClose, onDone }: { interventionId: number; description: string; comments: string; onClose: () => void; onDone: () => Promise<void> }) {
  const toast = useToast()
  const [desc, setDesc] = useState(description)
  const [notes, setNotes] = useState(comments)
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => interventionsApi.update(interventionId, desc.trim(), notes.trim()),
    onSuccess: async () => { toast.success('Intervention mise à jour'); await onDone(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })
  return (
    <Modal open title="Modifier l'intervention" onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button loading={mutation.isPending} onClick={() => { if (!desc.trim()) { setError('La description est obligatoire'); return } setError(null); mutation.mutate() }}>Enregistrer</Button></>}>
      <div className="space-y-4">
        <Field label="Description" htmlFor="edit-desc" error={error}><Textarea id="edit-desc" rows={4} value={desc} onChange={(e) => setDesc(e.target.value)} /></Field>
        <Field label="Commentaires" htmlFor="edit-notes"><Textarea id="edit-notes" rows={3} value={notes} onChange={(e) => setNotes(e.target.value)} /></Field>
      </div>
    </Modal>
  )
}
