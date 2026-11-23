import { useQuery } from '@tanstack/react-query'
import { statsApi } from '../../api/tickets'
import { techniciansApi } from '../../api/users'
import { Card, EmptyState, ErrorState, PageHeader, PageSpinner, TABLE, cx } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { AVAILABILITY_LABELS } from '../../lib/format'

/** Charge de travail des techniciens : tickets actifs rapportés à leur capacité maximale. */
export default function TechnicianPerformancePage() {
  const technicians = useQuery({ queryKey: ['technicians'], queryFn: () => techniciansApi.list() })
  const stats = useQuery({ queryKey: ['stats', 'overview'], queryFn: statsApi.overview })

  if (technicians.isLoading || stats.isLoading) return <PageSpinner />
  if (technicians.isError || stats.isError) return <ErrorState message={getErrorMessage(technicians.error ?? stats.error)} onRetry={() => { void technicians.refetch(); void stats.refetch() }} />
  const active = stats.data?.activeByTechnician ?? {}
  const rows = (technicians.data ?? []).map((t) => ({ t, load: active[String(t.userId)] ?? 0 })).sort((a, b) => b.load - a.load)

  return (
    <div className="space-y-6">
      <PageHeader title="Performance des techniciens" subtitle="Charge actuelle par rapport à la capacité maximale." />
      {rows.length === 0 ? <EmptyState title="Aucun technicien actif" /> : (
        <Card>
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Technicien</th><th className={TABLE.th}>Disponibilité</th><th className={TABLE.th}>Charge</th><th className={TABLE.th}>Compétences</th></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {rows.map(({ t, load }) => {
                  const ratio = Math.min(100, Math.round((load / Math.max(1, t.maxConcurrentTickets)) * 100))
                  return (
                    <tr key={t.userId} className={TABLE.row}>
                      <td className={TABLE.td}><p className="font-medium text-slate-900">{t.firstName} {t.lastName}</p><p className="text-xs text-slate-500">{t.email}</p></td>
                      <td className={TABLE.td}>{AVAILABILITY_LABELS[t.availability]}</td>
                      <td className={`${TABLE.td} w-64`}>
                        <div className="flex items-center gap-3">
                          <div className="h-2 flex-1 rounded-full bg-slate-100" role="progressbar" aria-valuenow={ratio} aria-valuemin={0} aria-valuemax={100} aria-label={`Charge de ${t.firstName}`}>
                            <div className={cx('h-2 rounded-full', ratio >= 100 ? 'bg-red-500' : ratio >= 70 ? 'bg-amber-500' : 'bg-emerald-500')} style={{ width: `${ratio}%` }} />
                          </div>
                          <span className="text-xs text-slate-600">{load}/{t.maxConcurrentTickets}</span>
                        </div>
                      </td>
                      <td className={`${TABLE.td} text-xs text-slate-500`}>{t.skills.join(', ') || '—'}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  )
}
