import { useQuery } from '@tanstack/react-query'
import { useDepartmentNames } from '../../api/hooks'
import { statsApi, ticketsApi } from '../../api/tickets'
import { StatsCharts } from '../../components/StatsCharts'
import { useToast } from '../../components/Toast'
import { Button, Card, ErrorState, PageHeader, PageSpinner, StatCard, TABLE } from '../../components/ui'
import { toCsv, downloadCsv } from '../../lib/csv'
import { getErrorMessage } from '../../lib/errors'
import { PRIORITY_LABELS, STATUS_LABELS, formatDateTime, formatDuration, formatPercent } from '../../lib/format'

export default function ReportsPage() {
  const toast = useToast()
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview })
  const departmentNames = useDepartmentNames()

  async function exportCsv() {
    try {
      const page = await ticketsApi.list({ size: 100 })
      const rows = page.content.map((t) => [t.reference, t.title, t.category.name, PRIORITY_LABELS[t.priority], STATUS_LABELS[t.status], t.createdByEmail, formatDateTime(t.createdAt), formatDateTime(t.slaResolutionDue), t.slaBreached ? 'Oui' : 'Non'])
      downloadCsv('tickets.csv', toCsv(['Référence', 'Titre', 'Catégorie', 'Priorité', 'Statut', 'Demandeur', 'Créé le', 'Échéance SLA', 'SLA dépassé'], rows))
      toast.success(`${rows.length} ticket(s) exporté(s)`)
    } catch (e) {
      toast.error(getErrorMessage(e))
    }
  }

  if (stats.isLoading) return <PageSpinner />
  if (stats.isError || !stats.data) return <ErrorState message={getErrorMessage(stats.error)} onRetry={() => void stats.refetch()} />
  const s = stats.data

  return (
    <div className="space-y-6">
      <PageHeader title="Rapports" subtitle="Indicateurs détaillés et export." actions={<Button variant="secondary" onClick={() => void exportCsv()}>Exporter les 100 derniers tickets (CSV)</Button>} />
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Résolution moyenne" value={formatDuration(s.averageResolutionMinutes)} />
        <StatCard label="Conformité SLA" value={formatPercent(s.slaComplianceRate)} hint="Tickets résolus dans les délais" />
        <StatCard label="Tickets résolus" value={s.resolved} tone="good" />
      </div>
      <StatsCharts stats={s} departmentNames={departmentNames} />
      <Card title="Détail par catégorie">
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Catégorie</th><th className={TABLE.th}>Tickets</th><th className={TABLE.th}>Part</th></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {Object.entries(s.byCategory).sort((a, b) => b[1] - a[1]).map(([name, count]) => (
                <tr key={name}><td className={TABLE.td}>{name}</td><td className={TABLE.td}>{count}</td><td className={TABLE.td}>{s.total ? `${((count / s.total) * 100).toFixed(0)} %` : '—'}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
    </div>
  )
}
