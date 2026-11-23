import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { ticketsApi } from '../../api/tickets'
import { useAuth } from '../../auth/AuthContext'
import { TicketTable } from '../../components/TicketTable'
import { Button, Card, EmptyState, ErrorState, PageHeader, PageSpinner, StatCard } from '../../components/ui'
import { activeTickets, countByStatus } from '../../lib/analytics'
import { getErrorMessage } from '../../lib/errors'

export default function EmployeeDashboardPage() {
  const { user } = useAuth()
  const query = useQuery({ queryKey: ['tickets', 'dashboard', 'employee'], queryFn: () => ticketsApi.list({ size: 100 }) })

  if (query.isLoading) return <PageSpinner />
  if (query.isError) return <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />
  const tickets = query.data?.content ?? []
  const counts = countByStatus(tickets)
  const toConfirm = tickets.filter((t) => t.status === 'RESOLVED')

  return (
    <div className="space-y-6">
      <PageHeader title={`Bonjour ${user?.firstName ?? ''}`} subtitle="Vos demandes en un coup d'œil." actions={<Link to="/employee/tickets/new"><Button>Signaler un problème</Button></Link>} />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Mes tickets" value={query.data?.totalElements ?? 0} />
        <StatCard label="En traitement" value={activeTickets(tickets).length} tone="warn" />
        <StatCard label="À confirmer" value={counts.RESOLVED ?? 0} tone={(counts.RESOLVED ?? 0) > 0 ? 'good' : 'default'} hint="Résolus, en attente de votre retour" />
        <StatCard label="Clos" value={counts.CLOSED ?? 0} />
      </div>

      {toConfirm.length > 0 && (
        <Card title="Merci de confirmer la résolution">
          <ul className="space-y-2 text-sm">
            {toConfirm.map((t) => (
              <li key={t.id} className="flex items-center justify-between gap-3">
                <span>{t.reference} — {t.title}</span>
                <Link to={`/tickets/${t.id}`}><Button variant="secondary" small>Ouvrir</Button></Link>
              </li>
            ))}
          </ul>
        </Card>
      )}

      <Card title="Mes derniers tickets" actions={<Link className="text-sm text-brand-600 hover:underline" to="/employee/tickets">Voir tout</Link>}>
        {tickets.length === 0
          ? <EmptyState title="Aucun ticket pour le moment" hint="Un souci ? Signalez-le, nous nous en occupons." />
          : <TicketTable tickets={tickets.slice(0, 5)} />}
      </Card>
    </div>
  )
}
