import { useQuery } from '@tanstack/react-query'
import { useDepartmentNames } from '../../api/hooks'
import { statsApi } from '../../api/tickets'
import { DistributionBars, toData } from '../../components/StatsCharts'
import { Card, EmptyState, ErrorState, PageHeader, PageSpinner, TABLE } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'

export default function DepartmentStatsPage() {
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview })
  const names = useDepartmentNames()

  if (stats.isLoading) return <PageSpinner />
  if (stats.isError || !stats.data) return <ErrorState message={getErrorMessage(stats.error)} onRetry={() => void stats.refetch()} />
  const data = toData(stats.data.byDepartment, names).sort((a, b) => b.value - a.value)
  const total = data.reduce((sum, d) => sum + d.value, 0)

  return (
    <div className="space-y-6">
      <PageHeader title="Statistiques par département" subtitle="Répartition des tickets par département demandeur." />
      {data.length === 0 ? <EmptyState title="Pas encore de données" /> : (
        <>
          <DistributionBars title="Tickets par département" data={data} color="#10b981" />
          <Card title="Détail">
            <div className={TABLE.wrapper}>
              <table className={TABLE.table}>
                <thead className={TABLE.head}><tr><th className={TABLE.th}>Département</th><th className={TABLE.th}>Tickets</th><th className={TABLE.th}>Part</th></tr></thead>
                <tbody className="divide-y divide-slate-100">
                  {data.map((d) => <tr key={d.name}><td className={TABLE.td}>{d.name}</td><td className={TABLE.td}>{d.value}</td><td className={TABLE.td}>{total ? `${((d.value / total) * 100).toFixed(0)} %` : '—'}</td></tr>)}
                </tbody>
              </table>
            </div>
          </Card>
        </>
      )}
    </div>
  )
}
