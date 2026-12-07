import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChangeEvent, FormEvent, useState } from 'react'
import { aiApi } from '../../api/ai'
import type { DocumentInfo } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { useToast } from '../../components/Toast'
import { Badge, Button, Card, EmptyState, ErrorState, Input, Modal, PageHeader, PageSpinner, ServiceUnavailable, TABLE } from '../../components/ui'
import { getErrorMessage, isServiceUnavailable } from '../../lib/errors'
import { formatBytes, formatDateTime } from '../../lib/format'

function StatusCell({ document }: { document: DocumentInfo }) {
  if (document.status === 'INDEXED') {
    return <Badge className="bg-emerald-100 text-emerald-800">Indexé · {document.chunkCount} passage{document.chunkCount > 1 ? 's' : ''}</Badge>
  }
  if (document.status === 'FAILED') {
    return (
      <span>
        <Badge className="bg-red-100 text-red-800">Échec</Badge>
        {document.error && <span className="ml-2 text-xs text-red-700">{document.error}</span>}
      </span>
    )
  }
  return <Badge className="bg-amber-100 text-amber-800">Indexation en cours…</Badge>
}

/** Documentation technique : questions en langage naturel (RAG) + gestion des PDF (ajout et suppression réservés à l'admin). */
export default function DocumentationPage() {
  const { user } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [question, setQuestion] = useState('')
  const [toDelete, setToDelete] = useState<DocumentInfo | null>(null)
  const canManage = user?.role === 'ADMIN'

  // Tant qu'un document est en cours d'indexation, on actualise la liste toutes les 3 s
  const documents = useQuery({
    queryKey: ['documents'],
    queryFn: aiApi.documents,
    retry: false,
    refetchInterval: (query) => (query.state.data?.some((d) => d.status === 'PROCESSING') ? 3000 : false),
  })
  const ask = useMutation({ mutationFn: (q: string) => aiApi.ask(q) })
  const upload = useMutation({
    mutationFn: (file: File) => aiApi.uploadDocument(file),
    onSuccess: async () => { toast.success('Document envoyé : indexation en cours'); await queryClient.invalidateQueries({ queryKey: ['documents'] }) },
    onError: (e) => toast.error(getErrorMessage(e)),
  })
  const remove = useMutation({
    mutationFn: (id: number) => aiApi.deleteDocument(id),
    onSuccess: async () => { toast.success('Document supprimé'); setToDelete(null); await queryClient.invalidateQueries({ queryKey: ['documents'] }) },
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (question.trim().length >= 3) ask.mutate(question.trim())
  }

  function onFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    if (!file.name.toLowerCase().endsWith('.pdf')) { toast.error('Seuls les fichiers PDF sont acceptés'); return }
    upload.mutate(file)
  }

  return (
    <div className="max-w-4xl space-y-6">
      <PageHeader title="Documentation technique" subtitle="Posez une question : la réponse s'appuie en priorité sur la documentation de votre organisation." />
      <Card>
        <form onSubmit={submit} className="flex gap-2">
          <Input aria-label="Question" placeholder="Ex. : Comment réinitialiser un point d'accès Wi-Fi ?" value={question} onChange={(e) => setQuestion(e.target.value)} />
          <Button type="submit" loading={ask.isPending} disabled={question.trim().length < 3}>Rechercher</Button>
        </form>
      </Card>

      {ask.isError && (isServiceUnavailable(ask.error) ? <ServiceUnavailable service="Le service de recherche documentaire" /> : <ErrorState message={getErrorMessage(ask.error)} />)}
      {ask.data && (
        <Card title="Réponse">
          {!ask.data.sufficient && (
            <p className="mb-3 rounded-lg bg-amber-50 p-3 text-sm text-amber-900">
              La documentation disponible ne permet pas de répondre avec certitude. Vérifiez auprès d'un collègue ou ajoutez la documentation manquante.
            </p>
          )}
          <p className="whitespace-pre-line text-sm text-slate-800">{ask.data.answer}</p>
          {ask.data.sources.length > 0 && (
            <div className="mt-4">
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">Sources</p>
              <ul className="mt-2 space-y-2">
                {ask.data.sources.map((s, index) => (
                  <li key={`${s.documentId}-${index}`} className="rounded-lg bg-slate-50 p-3 text-sm">
                    <p className="font-medium">{s.filename}{s.page ? <Badge className="ml-2 bg-slate-200 text-slate-700">p. {s.page}</Badge> : null}</p>
                    {s.excerpt && <p className="mt-1 text-xs text-slate-500">« {s.excerpt} »</p>}
                  </li>
                ))}
              </ul>
            </div>
          )}
        </Card>
      )}

      <Card title="Documents disponibles" actions={canManage && (
        <label className="cursor-pointer rounded-lg bg-brand-600 px-3 py-1.5 text-xs font-medium text-white shadow-sm hover:bg-brand-700">
          {upload.isPending ? 'Envoi…' : 'Ajouter un PDF'}
          <input type="file" accept=".pdf,application/pdf" className="sr-only" onChange={onFile} disabled={upload.isPending} />
        </label>
      )}>
        {canManage && (
          <p className="mb-4 rounded-lg bg-slate-50 p-3 text-xs text-slate-600">
            Ajoutez des PDF contenant du texte (20 Mo maximum). Les PDF scannés (images) ne sont pas pris en charge. L'indexation prend quelques secondes.
          </p>
        )}
        {documents.isLoading && <PageSpinner />}
        {documents.isError && (isServiceUnavailable(documents.error) ? <ServiceUnavailable service="Le service documentaire" /> : <ErrorState message={getErrorMessage(documents.error)} />)}
        {documents.data?.length === 0 && <EmptyState title="Aucun document" hint={canManage ? 'Utilisez « Ajouter un PDF » pour importer la documentation.' : 'La documentation technique apparaîtra ici une fois importée.'} />}
        {documents.data && documents.data.length > 0 && (
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}>
                <tr><th className={TABLE.th}>Fichier</th><th className={TABLE.th}>Taille</th><th className={TABLE.th}>Statut</th><th className={TABLE.th}>Ajouté le</th>{canManage && <th className={TABLE.th} />}</tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {documents.data.map((d) => (
                  <tr key={d.id}>
                    <td className={TABLE.td}>{d.filename}</td>
                    <td className={TABLE.td}>{formatBytes(d.sizeBytes)}</td>
                    <td className={TABLE.td}><StatusCell document={d} /></td>
                    <td className={`${TABLE.td} text-xs text-slate-500`}>{formatDateTime(d.createdAt)}</td>
                    {canManage && <td className={TABLE.td}><Button small variant="secondary" aria-label={`Supprimer ${d.filename}`} onClick={() => setToDelete(d)}>Supprimer</Button></td>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Modal open={toDelete !== null} title="Supprimer ce document ?" onClose={() => setToDelete(null)}>
        <p className="text-sm text-slate-700">« {toDelete?.filename} » et ses passages indexés seront supprimés. Les réponses ne pourront plus s'appuyer dessus.</p>
        <div className="mt-4 flex justify-end gap-2">
          <Button variant="secondary" onClick={() => setToDelete(null)}>Annuler</Button>
          <Button loading={remove.isPending} onClick={() => toDelete && remove.mutate(toDelete.id)}>Confirmer la suppression</Button>
        </div>
      </Modal>
    </div>
  )
}
