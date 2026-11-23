import { useState } from 'react'
import { NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { ROLE_LABELS, navFor } from '../auth/roles'
import { fullName } from '../lib/format'
import { NotificationBell } from './NotificationBell'
import { cx } from './ui'

export function Layout() {
  const { user, logout } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)
  if (!user) return null
  const items = navFor(user.role)

  const nav = (
    <nav className="space-y-1 px-3 py-4" aria-label="Navigation principale">
      {items.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          end={item.end}
          onClick={() => setMenuOpen(false)}
          className={({ isActive }) =>
            cx('block rounded-lg px-3 py-2 text-sm font-medium', isActive ? 'bg-brand-600 text-white' : 'text-slate-300 hover:bg-slate-800 hover:text-white')
          }
        >
          {item.label}
        </NavLink>
      ))}
    </nav>
  )

  return (
    <div className="min-h-screen lg:flex">
      <aside className="hidden w-64 shrink-0 bg-slate-900 lg:block">
        <div className="px-6 py-5 text-xl font-bold text-white">Smart<span className="text-brand-200">Ops</span></div>
        {nav}
      </aside>

      {menuOpen && (
        <div className="fixed inset-0 z-40 lg:hidden" onClick={() => setMenuOpen(false)}>
          <div className="absolute inset-0 bg-slate-900/50" />
          <aside className="relative h-full w-64 bg-slate-900" onClick={(event) => event.stopPropagation()}>
            <div className="px-6 py-5 text-xl font-bold text-white">SmartOps</div>
            {nav}
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex items-center justify-between border-b border-slate-200 bg-white/90 px-4 py-3 backdrop-blur">
          <button className="rounded p-2 text-slate-600 hover:bg-slate-100 lg:hidden" aria-label="Ouvrir le menu" onClick={() => setMenuOpen(true)}>☰</button>
          <div className="hidden lg:block" />
          <div className="flex items-center gap-3">
            <NotificationBell />
            <div className="hidden text-right sm:block">
              <p className="text-sm font-medium text-slate-900">{fullName(user)}</p>
              <p className="text-xs text-slate-500">{ROLE_LABELS[user.role]}</p>
            </div>
            <button onClick={() => void logout()} className="rounded-lg px-3 py-1.5 text-sm text-slate-600 ring-1 ring-slate-300 hover:bg-slate-50">
              Déconnexion
            </button>
          </div>
        </header>
        <main className="mx-auto w-full max-w-7xl flex-1 p-4 sm:p-6">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
