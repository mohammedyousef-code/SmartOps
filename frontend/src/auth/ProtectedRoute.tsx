import { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import type { Role } from '../api/types'
import { PageSpinner } from '../components/ui'
import { useAuth } from './AuthContext'
import { homePathFor } from './roles'

interface Props {
  roles?: Role[]
  children: ReactNode
}

/** Redirige vers /login si non connecté, vers l'accueil du rôle si le rôle n'est pas autorisé. */
export function ProtectedRoute({ roles, children }: Props) {
  const { user, status } = useAuth()
  const location = useLocation()

  if (status === 'loading') return <PageSpinner />
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />
  if (roles && !roles.includes(user.role)) return <Navigate to={homePathFor(user.role)} replace />
  return <>{children}</>
}

/** Regroupe des routes réservées à certains rôles : <Route element={<RoleRoute roles={['ADMIN']} />}>…</Route> */
export function RoleRoute({ roles }: { roles: Role[] }) {
  return (
    <ProtectedRoute roles={roles}>
      <Outlet />
    </ProtectedRoute>
  )
}
