import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { notificationsApi } from '../../api/notifications'
import { useAuth } from '../../auth/AuthContext'
import { Badge, Button, Card, EmptyState, ErrorState, PageHeader, PageSpinner, Pagination, TABLE, cx } from '../../components/ui'
import { useToast } from '../../components/Toast'
import { getErrorMessage } from '../../lib/errors'
import { formatDateTime } from '../../lib/format'

export default function NotificationsPage() {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [page, setPage] = useState(0)

  const list = useQuery({
    queryKey: ['notifications', 'list', unreadOnly, page],
    queryFn: () => notificationsApi.mine({ unreadOnly, page, size: 15 }),
    placeholderData: (previous) => previous,
  })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['notifications'] })

  const markRead = useMutation({ mutationFn: notificationsApi.markRead, onSuccess: refresh, onError: (e) => toast.error(getErrorMessage(e)) })
  const markAll = useMutation({
    mutationFn: notificationsApi.markAllRead,
    onSuccess: async (result) => {
      toast.success(`${result.updated} notification(s) marquée(s) comme lue(s)`)
      await refresh()
    },
    onError: (e) => toast.error(getErrorMessage(e)),
  })
  const failures = useQuery({ queryKey: ['notifications', 'failures'], queryFn: notificationsApi.deliveryFailures, enabled: user?.role === 'ADMIN' })

  return (
    <div className="space-y-6">
      <PageHeader
        title="Notifications"
        subtitle="Les événements qui vous concernent (tickets, assignations, SLA…)."
        actions={
          <>
            <Button variant="secondary" onClick={() => { setUnreadOnly((v) => !v); setPage(0) }}>
              {unreadOnly ? 'Afficher toutes' : 'Non lues seulement'}
            </Button>
            <Button variant="secondary" loading={markAll.isPending} onClick={() => markAll.mutate()}>Tout marquer comme lu</Button>
          </>
        }
      />

      {list.isLoading && <PageSpinner />}
      {list.isError && <ErrorState message={getErrorMessage(list.error)} onRetry={() => void list.refetch()} />}
      {list.data?.content.length === 0 && <EmptyState title="Aucune notification" />}
      {list.data && list.data.content.length > 0 && (
        <>
          <ul className="space-y-2">
            {list.data.content.map((n) => (
              <li key={n.id} className={cx('rounded-xl p-4 ring-1', n.read ? 'bg-white ring-slate-200' : 'bg-brand-50 ring-brand-200')}>
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div>
                    <p className="font-medium text-slate-900">{n.title} {!n.read && <Badge className="ml-2 bg-brand-600 text-white">Nouveau</Badge>}</p>
                    <p className="mt-1 whitespace-pre-line text-sm text-slate-600">{n.body}</p>
                    <p className="mt-2 text-xs text-slate-400">{formatDateTime(n.createdAt)}</p>
                  </div>
                  <div className="flex gap-2">
                    {n.ticketId && <Link to={`/tickets/${n.ticketId}`}><Button variant="secondary" small>Voir le ticket</Button></Link>}
                    {!n.read && <Button variant="ghost" small onClick={() => markRead.mutate(n.id)}>Marquer comme lue</Button>}
                  </div>
                </div>
              </li>
            ))}
          </ul>
          <Pagination page={list.data.page} totalPages={list.data.totalPages} onChange={setPage} />
        </>
      )}

      {user?.role === 'ADMIN' && failures.data && failures.data.length > 0 && (
        <Card title="Emails non distribués (abandonnés après 5 tentatives)">
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Destinataire</th><th className={TABLE.th}>Sujet</th><th className={TABLE.th}>Tentatives</th><th className={TABLE.th}>Dernière erreur</th></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {failures.data.map((f) => (
                  <tr key={f.id}><td className={TABLE.td}>{f.recipientEmail}</td><td className={TABLE.td}>{f.title}</td><td className={TABLE.td}>{f.attempts}</td><td className={`${TABLE.td} text-xs text-red-600`}>{f.lastError}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
    </div>
  )
}
