import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { notificationsApi } from '../api/notifications'
import { formatDateTime } from '../lib/format'
import { cx } from './ui'

/** Cloche avec compteur de notifications non lues (actualisé toutes les 30 s). */
export function NotificationBell() {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const container = useRef<HTMLDivElement>(null)

  const unread = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: notificationsApi.unreadCount,
    refetchInterval: 30_000,
  })
  const latest = useQuery({
    queryKey: ['notifications', 'latest'],
    queryFn: () => notificationsApi.mine({ unreadOnly: true, size: 5 }),
    enabled: open,
  })

  useEffect(() => {
    if (!open) return
    const onClick = (event: MouseEvent) => {
      if (container.current && !container.current.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('mousedown', onClick)
    return () => document.removeEventListener('mousedown', onClick)
  }, [open])

  const count = unread.data ?? 0

  async function markRead(id: number) {
    await notificationsApi.markRead(id)
    await queryClient.invalidateQueries({ queryKey: ['notifications'] })
  }

  return (
    <div className="relative" ref={container}>
      <button
        aria-label={`Notifications${count ? ` (${count} non lues)` : ''}`}
        className="relative rounded-full p-2 text-slate-500 hover:bg-slate-100"
        onClick={() => setOpen((value) => !value)}
      >
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <path d="M18 8a6 6 0 10-12 0c0 7-3 9-3 9h18s-3-2-3-9M13.7 21a2 2 0 01-3.4 0" />
        </svg>
        {count > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-bold text-white">
            {count > 99 ? '99+' : count}
          </span>
        )}
      </button>
      {open && (
        <div className="absolute right-0 z-40 mt-2 w-80 rounded-xl bg-white shadow-xl ring-1 ring-slate-200">
          <div className="max-h-96 divide-y divide-slate-100 overflow-y-auto">
            {latest.isLoading && <p className="p-4 text-sm text-slate-500">Chargement…</p>}
            {latest.data?.content.length === 0 && <p className="p-4 text-sm text-slate-500">Aucune notification non lue.</p>}
            {latest.data?.content.map((n) => (
              <div key={n.id} className="p-3">
                <p className="text-sm font-medium text-slate-900">{n.title}</p>
                <p className="mt-0.5 text-xs text-slate-500">{formatDateTime(n.createdAt)}</p>
                <div className="mt-1 flex gap-3 text-xs">
                  {n.ticketId && <Link className="text-brand-600 hover:underline" to={`/tickets/${n.ticketId}`} onClick={() => { void markRead(n.id); setOpen(false) }}>Voir le ticket</Link>}
                  <button className="text-slate-500 hover:underline" onClick={() => void markRead(n.id)}>Marquer comme lue</button>
                </div>
              </div>
            ))}
          </div>
          <Link to="/notifications" onClick={() => setOpen(false)} className={cx('block border-t border-slate-100 px-4 py-2.5 text-center text-sm font-medium text-brand-600 hover:bg-slate-50')}>
            Toutes les notifications
          </Link>
        </div>
      )}
    </div>
  )
}
