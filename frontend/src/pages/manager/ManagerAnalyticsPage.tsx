import { useQuery } from '@tanstack/react-query'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { useDepartmentNames } from '../../api/hooks'
import { statsApi, ticketsApi } from '../../api/tickets'
import { StatsCharts } from '../../components/StatsCharts'
import { Card, EmptyState, ErrorState, PageHeader, PageSpinner, StatCard } from '../../components/ui'
import { monthlyEvolution, recurringTitles } from '../../lib/analytics'
import { getErrorMessage } from '../../lib/errors'
import { formatDuration, formatPercent } from '../../lib/format'

export default function ManagerAnalyticsPage() {
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview, refetchInterval: 60_000 })
  const recent = useQuery({ queryKey: ['tickets', 'analytics', 'latest-100'], queryFn: () => ticketsApi.list({ size: 100 }) })
  const departmentNames = useDepartmentNames()

  if (stats.isLoading) return <PageSpinner />
  if (stats.isError || !stats.data) return <ErrorState message={getErrorMessage(stats.error)} onRetry={() => void stats.refetch()} />
  const s = stats.data
  const latest = recent.data?.content ?? []
  const evolution = monthlyEvolution(latest, 6)
  const recurring = recurringTitles(latest)

  return (
    <div className="space-y-6">
      <PageHeader title="Analytique" subtitle="Performance opérationnelle de la plateforme." />
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard label="Tickets" value={s.total} hint={`${s.open} ouvert(s)`} />
        <StatCard label="Critiques actifs" value={s.activeCritical} tone={s.activeCritical > 0 ? 'bad' : 'good'} />
        <StatCard label="Résolution moyenne" value={formatDuration(s.averageResolutionMinutes)} />
        <StatCard label="Conformité SLA" value={formatPercent(s.slaComplianceRate)} tone={s.slaComplianceRate === null ? 'default' : s.slaComplianceRate >= 90 ? 'good' : s.slaComplianceRate >= 75 ? 'warn' : 'bad'} />
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <Card title="Évolution mensuelle des incidents">
          <div className="h-64" role="img" aria-label="Évolution mensuelle des incidents">
            <ResponsiveContainer>
              <BarChart data={evolution} margin={{ left: -10 }}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                <Tooltip />
                <Bar dataKey="value" name="Tickets créés" fill="#4f46e5" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <p className="mt-2 text-xs text-slate-400">Calculé sur les 100 derniers tickets.</p>
        </Card>
        <Card title="Incidents récurrents">
          {recurring.length === 0
            ? <EmptyState title="Aucun incident récurrent détecté" hint="Titres identiques apparaissant au moins 2 fois (100 derniers tickets)." />
            : <ul className="space-y-2 text-sm">{recurring.map((r) => <li key={r.title} className="flex justify-between gap-3"><span className="truncate">{r.title}</span><span className="font-semibold text-brand-700">× {r.count}</span></li>)}</ul>}
        </Card>
      </div>
      <StatsCharts stats={s} departmentNames={departmentNames} />
    </div>
  )
}
