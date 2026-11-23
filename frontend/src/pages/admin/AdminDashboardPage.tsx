import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useDepartmentNames } from '../../api/hooks'
import { statsApi, ticketsApi } from '../../api/tickets'
import { StatsCharts } from '../../components/StatsCharts'
import { TicketTable } from '../../components/TicketTable'
import { Card, ErrorState, PageHeader, PageSpinner, StatCard } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { formatDuration, formatPercent } from '../../lib/format'

export default function AdminDashboardPage() {
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview, refetchInterval: 60_000 })
  const recent = useQuery({ queryKey: ['tickets', 'dashboard', 'admin'], queryFn: () => ticketsApi.list({ size: 6 }) })
  const departmentNames = useDepartmentNames()

  if (stats.isLoading) return <PageSpinner />
  if (stats.isError || !stats.data) return <ErrorState message={getErrorMessage(stats.error)} onRetry={() => void stats.refetch()} />
  const s = stats.data
  const compliance = s.slaComplianceRate

  return (
    <div className="space-y-6">
      <PageHeader title="Tableau de bord" subtitle="Vue d'ensemble de la plateforme." />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <StatCard label="Total" value={s.total} />
        <StatCard label="Ouverts" value={s.open} tone={s.open > 0 ? 'warn' : 'default'} hint="À assigner" />
        <StatCard label="Critiques actifs" value={s.activeCritical} tone={s.activeCritical > 0 ? 'bad' : 'good'} />
        <StatCard label="Résolus" value={s.resolved} tone="good" />
        <StatCard label="Résolution moyenne" value={formatDuration(s.averageResolutionMinutes)} />
        <StatCard label="Conformité SLA" value={formatPercent(compliance)} tone={compliance === null ? 'default' : compliance >= 90 ? 'good' : compliance >= 75 ? 'warn' : 'bad'} />
      </div>
      <StatsCharts stats={s} departmentNames={departmentNames} />
      <Card title="Derniers tickets" actions={<Link className="text-sm text-brand-600 hover:underline" to="/admin/tickets">Voir tout</Link>}>
        {recent.data && <TicketTable tickets={recent.data.content} showCreator />}
      </Card>
    </div>
  )
}
