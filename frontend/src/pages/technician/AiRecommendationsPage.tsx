import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { aiApi } from '../../api/ai'
import { ticketsApi } from '../../api/tickets'
import { useAuth } from '../../auth/AuthContext'
import { Badge, Card, EmptyState, ErrorState, PageHeader, PageSpinner, Select, ServiceUnavailable } from '../../components/ui'
import { getErrorMessage, isNotFound, isServiceUnavailable } from '../../lib/errors'

/**
 * Suggestions de l'IA pour un ticket. Ce sont des SUGGESTIONS, jamais des diagnostics garantis.
 * Si le service IA est indisponible, la page l'indique et le reste de l'application continue de fonctionner.
 */
export default function AiRecommendationsPage() {
  const { user } = useAuth()
  const [ticketId, setTicketId] = useState('')
  const tickets = useQuery({
    queryKey: ['tickets', 'assigned-for-ai', user?.id],
    queryFn: () => ticketsApi.list({ assignedTo: user?.id, size: 50 }),
    enabled: !!user,
  })
  const analysis = useQuery({
    queryKey: ['ai', 'analysis', ticketId],
    queryFn: () => aiApi.analysis(Number(ticketId)),
    enabled: !!ticketId,
    retry: false,
  })

  return (
    <div className="max-w-4xl space-y-6">
      <PageHeader title="Recommandations IA" subtitle="Analyse d'un ticket : résumé, causes possibles, incidents similaires et documentation conseillée." />
      <Card>
        <Select aria-label="Ticket à analyser" value={ticketId} onChange={(e) => setTicketId(e.target.value)}>
          <option value="">Choisir un de vos tickets…</option>
          {tickets.data?.content.map((t) => <option key={t.id} value={t.id}>{t.reference} — {t.title}</option>)}
        </Select>
      </Card>

      {!ticketId && <EmptyState title="Sélectionnez un ticket" hint="Les suggestions s'affichent ici." />}
      {ticketId && analysis.isLoading && <PageSpinner />}
      {ticketId && analysis.isError && (isNotFound(analysis.error)
        ? <EmptyState title="Analyse pas encore disponible" hint="L'analyse arrive quelques secondes après la création du ticket. Si elle n'apparaît pas, le service IA est peut-être indisponible." />
        : isServiceUnavailable(analysis.error)
          ? <ServiceUnavailable service="Le service d'analyse IA" />
          : <ErrorState message={getErrorMessage(analysis.error)} />)}
      {analysis.data && (
        <div className="space-y-4">
          <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">
            Ces éléments sont des suggestions automatiques{analysis.data.source === 'FALLBACK' ? ' (mode dégradé : analyse par règles, sans résumé ni similarité)' : ''}. Ils ne remplacent pas votre diagnostic.
          </p>
          {analysis.data.summary && <Card title="Résumé"><p className="text-sm text-slate-700">{analysis.data.summary}</p></Card>}
          {analysis.data.possibleCauses && analysis.data.possibleCauses.length > 0 && (
            <Card title="Causes possibles"><ul className="list-disc space-y-1 pl-5 text-sm text-slate-700">{analysis.data.possibleCauses.map((c) => <li key={c}>{c}</li>)}</ul></Card>
          )}
          {analysis.data.similarTickets && analysis.data.similarTickets.length > 0 && (
            <Card title="Incidents similaires"><ul className="space-y-1 text-sm">{analysis.data.similarTickets.map((s) => <li key={s.id}><Link className="text-brand-600 hover:underline" to={`/tickets/${s.id}`}>{s.reference}</Link> — {s.title}</li>)}</ul></Card>
          )}
          {analysis.data.recommendedDocs && analysis.data.recommendedDocs.length > 0 && (
            <Card title="Documentation conseillée"><ul className="space-y-1 text-sm">{analysis.data.recommendedDocs.map((d) => <li key={`${d.documentId}-${d.page ?? 0}`}>{d.filename}{d.page ? <Badge className="ml-2 bg-slate-100 text-slate-600">p. {d.page}</Badge> : null}</li>)}</ul></Card>
          )}
        </div>
      )}
    </div>
  )
}
