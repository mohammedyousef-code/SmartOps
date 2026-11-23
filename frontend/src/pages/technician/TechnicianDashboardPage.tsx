import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { interventionsApi } from '../../api/interventions'
import { ticketsApi } from '../../api/tickets'
import { useAuth } from '../../auth/AuthContext'
import { TicketTable } from '../../components/TicketTable'
import { Card, EmptyState, ErrorState, PageHeader, PageSpinner, StatCard } from '../../components/ui'
import { activeTickets, countByStatus, urgentTickets } from '../../lib/analytics'
import { getErrorMessage } from '../../lib/errors'
import { formatDuration } from '../../lib/format'

export default function TechnicianDashboardPage() {
  const { user } = useAuth()
  const tickets = useQuery({
    queryKey: ['tickets', 'dashboard', 'technician', user?.id],
    queryFn: () => ticketsApi.list({ assignedTo: user?.id, size: 100 }),
    enabled: !!user,
  })
  const interventions = useQuery({ queryKey: ['interventions', 'dashboard'], queryFn: () => interventionsApi.list({ size: 100 }), retry: false })

  if (tickets.isLoading) return <PageSpinner />
  if (tickets.isError) return <ErrorState message={getErrorMessage(tickets.error)} onRetry={() => void tickets.refetch()} />
  const list = tickets.data?.content ?? []
  const active = activeTickets(list)
  const counts = countByStatus(list)
  const urgent = urgentTickets(list)
  const interventionList = interventions.data?.content ?? []
  const pendingInterventions = interventionList.filter((i) => i.status === 'PLANNED' || i.status === 'IN_PROGRESS').length
  const completed = interventionList.filter((i) => i.status === 'COMPLETED')
  const durations = completed.map((i) => i.durationMinutes).filter((d): d is number => d !== null)
  const average = durations.length ? durations.reduce((sum, d) => sum + d, 0) / durations.length : null

  return (
    <div className="space-y-6">
      <PageHeader title={`Bonjour ${user?.firstName ?? ''}`} subtitle="Votre charge de travail et vos priorités." />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Tickets actifs" value={active.length} hint="Charge de travail actuelle" />
        <StatCard label="À accepter" value={counts.ASSIGNED ?? 0} tone={(counts.ASSIGNED ?? 0) > 0 ? 'warn' : 'default'} />
        <StatCard label="SLA à surveiller" value={urgent.length} tone={urgent.length > 0 ? 'bad' : 'good'} hint="Échéance dépassée ou < 1 h" />
        <StatCard label="Résolus (total)" value={(counts.RESOLVED ?? 0) + (counts.CLOSED ?? 0)} tone="good" />
      </div>
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Interventions en attente" value={interventions.isError ? '—' : pendingInterventions} />
        <StatCard label="Interventions terminées" value={interventions.isError ? '—' : completed.length} />
        <StatCard label="Durée moyenne d'intervention" value={formatDuration(average)} />
      </div>

      <Card title="À traiter en priorité" actions={<Link className="text-sm text-brand-600 hover:underline" to="/technician/tickets">Tous mes tickets</Link>}>
        {active.length === 0
          ? <EmptyState title="Rien à traiter" hint="Aucun ticket actif ne vous est assigné." />
          : <TicketTable tickets={[...active].sort((a, b) => a.slaResolutionDue.localeCompare(b.slaResolutionDue)).slice(0, 6)} showCreator />}
      </Card>
    </div>
  )
}
