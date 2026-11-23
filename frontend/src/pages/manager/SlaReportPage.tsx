import { useQuery } from '@tanstack/react-query'
import { slaApi, statsApi, ticketsApi } from '../../api/tickets'
import { TicketTable } from '../../components/TicketTable'
import { Card, EmptyState, ErrorState, PageHeader, PageSpinner, StatCard, TABLE } from '../../components/ui'
import { urgentTickets } from '../../lib/analytics'
import { getErrorMessage } from '../../lib/errors'
import { PRIORITY_LABELS, formatDuration, formatPercent } from '../../lib/format'

export default function SlaReportPage() {
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview })
  const policies = useQuery({ queryKey: ['sla-policies'], queryFn: slaApi.list })
  const tickets = useQuery({ queryKey: ['tickets', 'sla-report'], queryFn: () => ticketsApi.list({ size: 100 }) })

  if (stats.isLoading) return <PageSpinner />
  if (stats.isError || !stats.data) return <ErrorState message={getErrorMessage(stats.error)} onRetry={() => void stats.refetch()} />
  const list = tickets.data?.content ?? []
  const breached = list.filter((t) => t.slaBreached)
  const atRisk = urgentTickets(list).filter((t) => !t.slaBreached)
  const rate = stats.data.slaComplianceRate

  return (
    <div className="space-y-6">
      <PageHeader title="Rapport SLA" subtitle="Respect des délais de réponse et de résolution." />
      <div className="grid gap-4 sm:grid-cols-3">
        <StatCard label="Conformité (tickets résolus)" value={formatPercent(rate)} tone={rate === null ? 'default' : rate >= 90 ? 'good' : rate >= 75 ? 'warn' : 'bad'} />
        <StatCard label="SLA dépassés" value={breached.length} tone={breached.length > 0 ? 'bad' : 'good'} hint="100 derniers tickets" />
        <StatCard label="À risque (< 1 h)" value={atRisk.length} tone={atRisk.length > 0 ? 'warn' : 'good'} />
      </div>
      <Card title="Politiques en vigueur">
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Priorité</th><th className={TABLE.th}>Réponse</th><th className={TABLE.th}>Résolution</th><th className={TABLE.th}>Alerte à</th></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {policies.data?.map((p) => <tr key={p.priority}><td className={`${TABLE.td} font-medium`}>{PRIORITY_LABELS[p.priority]}</td><td className={TABLE.td}>{formatDuration(p.responseMinutes)}</td><td className={TABLE.td}>{formatDuration(p.resolutionMinutes)}</td><td className={TABLE.td}>{p.warningThresholdPct} %</td></tr>)}
            </tbody>
          </table>
        </div>
      </Card>
      <Card title="Tickets dont le SLA est dépassé">
        {breached.length === 0 ? <EmptyState title="Aucun dépassement" /> : <TicketTable tickets={breached} showCreator />}
      </Card>
    </div>
  )
}
