import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth/AuthContext'
import { ProtectedRoute, RoleRoute } from './auth/ProtectedRoute'
import { homePathFor } from './auth/roles'
import { Layout } from './components/Layout'
import { PageSpinner } from './components/ui'

const LoginPage = lazy(() => import('./pages/public/LoginPage'))
const ForgotPasswordPage = lazy(() => import('./pages/public/ForgotPasswordPage'))
const ResetPasswordPage = lazy(() => import('./pages/public/ResetPasswordPage'))
const NotFoundPage = lazy(() => import('./pages/public/NotFoundPage'))

const TicketListPage = lazy(() => import('./pages/shared/TicketListPage'))
const TicketDetailPage = lazy(() => import('./pages/shared/TicketDetailPage'))
const NotificationsPage = lazy(() => import('./pages/shared/NotificationsPage'))
const ProfilePage = lazy(() => import('./pages/shared/ProfilePage'))

const AdminDashboardPage = lazy(() => import('./pages/admin/AdminDashboardPage'))
const UsersPage = lazy(() => import('./pages/admin/UsersPage'))
const DepartmentsPage = lazy(() => import('./pages/admin/DepartmentsPage'))
const TechniciansPage = lazy(() => import('./pages/admin/TechniciansPage'))
const AssignmentPage = lazy(() => import('./pages/admin/AssignmentPage'))
const SlaConfigPage = lazy(() => import('./pages/admin/SlaConfigPage'))
const ReportsPage = lazy(() => import('./pages/admin/ReportsPage'))
const AuditLogsPage = lazy(() => import('./pages/admin/AuditLogsPage'))

const EmployeeDashboardPage = lazy(() => import('./pages/employee/EmployeeDashboardPage'))
const CreateTicketPage = lazy(() => import('./pages/employee/CreateTicketPage'))

const TechnicianDashboardPage = lazy(() => import('./pages/technician/TechnicianDashboardPage'))
const InterventionsPage = lazy(() => import('./pages/technician/InterventionsPage'))
const InterventionDetailPage = lazy(() => import('./pages/technician/InterventionDetailPage'))
const AiRecommendationsPage = lazy(() => import('./pages/technician/AiRecommendationsPage'))
const DocumentationPage = lazy(() => import('./pages/technician/DocumentationPage'))

const ManagerAnalyticsPage = lazy(() => import('./pages/manager/ManagerAnalyticsPage'))
const DepartmentStatsPage = lazy(() => import('./pages/manager/DepartmentStatsPage'))
const TechnicianPerformancePage = lazy(() => import('./pages/manager/TechnicianPerformancePage'))
const SlaReportPage = lazy(() => import('./pages/manager/SlaReportPage'))

function RootRedirect() {
  const { user, status } = useAuth()
  if (status === 'loading') return <PageSpinner />
  return <Navigate to={user ? homePathFor(user.role) : '/login'} replace />
}

function AssignedTicketsPage() {
  const { user } = useAuth()
  return <TicketListPage title="Tickets assignés" subtitle="Les tickets dont vous êtes responsable." fixed={{ assignedTo: user?.id }} showCreator />
}

export default function App() {
  return (
    <Suspense fallback={<PageSpinner />}>
      <Routes>
        <Route path="/" element={<RootRedirect />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />

        <Route element={<ProtectedRoute><Layout /></ProtectedRoute>}>
          {/* Administrateur */}
          <Route element={<RoleRoute roles={['ADMIN']} />}>
            <Route path="/admin" element={<AdminDashboardPage />} />
            <Route path="/admin/users" element={<UsersPage />} />
            <Route path="/admin/departments" element={<DepartmentsPage />} />
            <Route path="/admin/technicians" element={<TechniciansPage />} />
            <Route path="/admin/tickets" element={<TicketListPage title="Tickets" subtitle="Tous les tickets de la plateforme." showCreator />} />
            <Route path="/admin/assignment" element={<AssignmentPage />} />
            <Route path="/admin/sla" element={<SlaConfigPage />} />
            <Route path="/admin/reports" element={<ReportsPage />} />
            <Route path="/admin/audit" element={<AuditLogsPage />} />
            <Route path="/admin/docs" element={<DocumentationPage />} />
          </Route>

          {/* Manager */}
          <Route element={<RoleRoute roles={['MANAGER']} />}>
            <Route path="/manager" element={<ManagerAnalyticsPage />} />
            <Route path="/manager/departments" element={<DepartmentStatsPage />} />
            <Route path="/manager/technicians" element={<TechnicianPerformancePage />} />
            <Route path="/manager/sla" element={<SlaReportPage />} />
            <Route path="/manager/docs" element={<DocumentationPage />} />
            <Route path="/manager/tickets" element={<TicketListPage title="Tickets" subtitle="Suivi des tickets (lecture)." showCreator />} />
          </Route>

          {/* Technicien */}
          <Route element={<RoleRoute roles={['TECHNICIAN']} />}>
            <Route path="/technician" element={<TechnicianDashboardPage />} />
            <Route path="/technician/tickets" element={<AssignedTicketsPage />} />
            <Route path="/technician/interventions" element={<InterventionsPage />} />
            <Route path="/technician/reports" element={<InterventionsPage reportsOnly />} />
            <Route path="/technician/ai" element={<AiRecommendationsPage />} />
            <Route path="/technician/docs" element={<DocumentationPage />} />
          </Route>

          {/* Employé */}
          <Route element={<RoleRoute roles={['EMPLOYEE']} />}>
            <Route path="/employee" element={<EmployeeDashboardPage />} />
            <Route path="/employee/tickets/new" element={<CreateTicketPage />} />
            <Route path="/employee/tickets" element={<TicketListPage title="Mes tickets" subtitle="Suivez l'avancement de vos demandes." createLink="/employee/tickets/new" />} />
          </Route>

          {/* Communs */}
          <Route path="/tickets/:id" element={<TicketDetailPage />} />
          <Route element={<RoleRoute roles={['ADMIN', 'MANAGER', 'TECHNICIAN']} />}>
            <Route path="/interventions/:id" element={<InterventionDetailPage />} />
          </Route>
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/profile" element={<ProfilePage />} />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </Suspense>
  )
}
