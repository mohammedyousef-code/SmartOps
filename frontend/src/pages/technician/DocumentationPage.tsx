import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ChangeEvent, FormEvent, useState } from 'react'
import { aiApi } from '../../api/ai'
import { useAuth } from '../../auth/AuthContext'
import { useToast } from '../../components/Toast'
import { Badge, Button, Card, EmptyState, ErrorState, Input, PageHeader, PageSpinner, ServiceUnavailable, TABLE } from '../../components/ui'
import { getErrorMessage, isServiceUnavailable } from '../../lib/errors'
import { formatBytes, formatDateTime } from '../../lib/format'

/** Documentation technique : questions en langage naturel (RAG) + liste des documents indexés. */
export default function DocumentationPage() {
  const { user } = useAuth()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [question, setQuestion] = useState('')

  const documents = useQuery({ queryKey: ['documents'], queryFn: aiApi.documents, retry: false })
  const ask = useMutation({ mutationFn: (q: string) => aiApi.ask(q) })
  const upload = useMutation({
    mutationFn: (file: File) => aiApi.uploadDocument(file),
    onSuccess: async () => { toast.success('Document envoyé : indexation en cours'); await queryClient.invalidateQueries({ queryKey: ['documents'] }) },
    onError: (e) => toast.error(getErrorMessage(e)),
  })
  const canUpload = user?.role === 'ADMIN'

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

      <Card title="Documents disponibles" actions={canUpload && (
        <label className="cursor-pointer rounded-lg bg-white px-3 py-1.5 text-xs font-medium text-slate-700 shadow-sm ring-1 ring-slate-300 hover:bg-slate-50">
          {upload.isPending ? 'Envoi…' : 'Ajouter un PDF'}
          <input type="file" accept=".pdf" className="sr-only" onChange={onFile} disabled={upload.isPending} />
        </label>
      )}>
        {documents.isLoading && <PageSpinner />}
        {documents.isError && (isServiceUnavailable(documents.error) ? <ServiceUnavailable service="Le service documentaire" /> : <ErrorState message={getErrorMessage(documents.error)} />)}
        {documents.data?.length === 0 && <EmptyState title="Aucun document" hint="La documentation technique apparaîtra ici une fois importée." />}
        {documents.data && documents.data.length > 0 && (
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Fichier</th><th className={TABLE.th}>Taille</th><th className={TABLE.th}>Statut</th><th className={TABLE.th}>Ajouté le</th></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {documents.data.map((d) => (
                  <tr key={d.id}><td className={TABLE.td}>{d.filename}</td><td className={TABLE.td}>{formatBytes(d.sizeBytes)}</td><td className={TABLE.td}>{d.status}</td><td className={`${TABLE.td} text-xs text-slate-500`}>{formatDateTime(d.createdAt)}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  )
}
