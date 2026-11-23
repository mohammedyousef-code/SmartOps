import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FormEvent, useState } from 'react'
import { useDepartments } from '../../api/hooks'
import type { Role, UserResponse } from '../../api/types'
import { CreateUserBody, UserQuery, usersApi } from '../../api/users'
import { useAuth } from '../../auth/AuthContext'
import { ROLE_LABELS } from '../../auth/roles'
import { useToast } from '../../components/Toast'
import { Badge, Button, EmptyState, ErrorState, Field, Input, Modal, PageHeader, PageSpinner, Pagination, Select, TABLE } from '../../components/ui'
import { getErrorMessage, getFieldErrors } from '../../lib/errors'
import { formatDateTime } from '../../lib/format'
import { hasErrors, validateEmail, validatePassword, validateRequired } from '../../lib/validation'

const ROLES = Object.keys(ROLE_LABELS) as Role[]

export default function UsersPage() {
  const { user: me } = useAuth()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [q, setQ] = useState('')
  const [role, setRole] = useState<Role | ''>('')
  const [active, setActive] = useState('')
  const [page, setPage] = useState(0)
  const [editing, setEditing] = useState<UserResponse | 'new' | null>(null)

  const params: UserQuery = { q: q || undefined, role: role || undefined, active: active === '' ? undefined : active === 'true', page, size: 15 }
  const query = useQuery({ queryKey: ['users', params], queryFn: () => usersApi.list(params), placeholderData: (previous) => previous })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['users'] })

  const toggle = useMutation({
    mutationFn: (u: UserResponse) => usersApi.setActive(u.id, !u.active),
    onSuccess: async (u) => { toast.success(u.active ? 'Compte réactivé' : 'Compte désactivé'); await refresh() },
    onError: (e) => toast.error(getErrorMessage(e)),
  })
  const resync = useMutation({
    mutationFn: usersApi.resyncEvents,
    onSuccess: (r) => toast.success(`${r.published} utilisateur(s) resynchronisé(s) vers les notifications`),
    onError: (e) => toast.error(getErrorMessage(e)),
  })

  return (
    <div>
      <PageHeader
        title="Utilisateurs"
        subtitle="Création, rôles et activation des comptes."
        actions={<><Button variant="secondary" loading={resync.isPending} onClick={() => resync.mutate()}>Resynchroniser les notifications</Button><Button onClick={() => setEditing('new')}>Nouvel utilisateur</Button></>}
      />
      <div className="mb-4 grid gap-3 sm:grid-cols-3">
        <Input aria-label="Rechercher" placeholder="Nom ou email…" value={q} onChange={(e) => { setQ(e.target.value); setPage(0) }} />
        <Select aria-label="Rôle" value={role} onChange={(e) => { setRole(e.target.value as Role | ''); setPage(0) }}>
          <option value="">Tous les rôles</option>
          {ROLES.map((r) => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}
        </Select>
        <Select aria-label="État" value={active} onChange={(e) => { setActive(e.target.value); setPage(0) }}>
          <option value="">Actifs et inactifs</option>
          <option value="true">Actifs</option>
          <option value="false">Désactivés</option>
        </Select>
      </div>

      {query.isLoading && <PageSpinner />}
      {query.isError && <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />}
      {query.data?.content.length === 0 && <EmptyState title="Aucun utilisateur" />}
      {query.data && query.data.content.length > 0 && (
        <>
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Nom</th><th className={TABLE.th}>Email</th><th className={TABLE.th}>Rôle</th><th className={TABLE.th}>Département</th><th className={TABLE.th}>État</th><th className={TABLE.th}>Créé le</th><th className={TABLE.th} /></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {query.data.content.map((u) => (
                  <tr key={u.id} className={TABLE.row}>
                    <td className={`${TABLE.td} font-medium text-slate-900`}>{u.firstName} {u.lastName}</td>
                    <td className={TABLE.td}>{u.email}</td>
                    <td className={TABLE.td}><Badge className="bg-brand-50 text-brand-700">{ROLE_LABELS[u.role]}</Badge></td>
                    <td className={TABLE.td}>{u.departmentName ?? '—'}</td>
                    <td className={TABLE.td}>{u.active ? <Badge className="bg-emerald-100 text-emerald-800">Actif</Badge> : <Badge className="bg-slate-200 text-slate-600">Désactivé</Badge>}</td>
                    <td className={`${TABLE.td} text-xs text-slate-500`}>{formatDateTime(u.createdAt)}</td>
                    <td className={`${TABLE.td} whitespace-nowrap text-right`}>
                      <Button variant="ghost" small onClick={() => setEditing(u)}>Modifier</Button>
                      <Button variant="ghost" small disabled={u.id === me?.id && u.active} loading={toggle.isPending && toggle.variables?.id === u.id} onClick={() => toggle.mutate(u)}>{u.active ? 'Désactiver' : 'Réactiver'}</Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={query.data.page} totalPages={query.data.totalPages} onChange={setPage} />
        </>
      )}

      {editing && <UserDialog target={editing} onClose={() => setEditing(null)} onSaved={refresh} />}
    </div>
  )
}

function UserDialog({ target, onClose, onSaved }: { target: UserResponse | 'new'; onClose: () => void; onSaved: () => Promise<void> }) {
  const isNew = target === 'new'
  const existing = isNew ? null : target
  const toast = useToast()
  const departments = useDepartments()
  const [email, setEmail] = useState(existing?.email ?? '')
  const [firstName, setFirstName] = useState(existing?.firstName ?? '')
  const [lastName, setLastName] = useState(existing?.lastName ?? '')
  const [role, setRole] = useState<Role>(existing?.role ?? 'EMPLOYEE')
  const [departmentId, setDepartmentId] = useState(existing?.departmentId ? String(existing.departmentId) : '')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Record<string, string | null>>({})

  const mutation = useMutation({
    mutationFn: () => {
      const dept = departmentId ? Number(departmentId) : null
      if (isNew) {
        const body: CreateUserBody = { email: email.trim(), firstName: firstName.trim(), lastName: lastName.trim(), role, departmentId: dept, password }
        return usersApi.create(body)
      }
      return usersApi.update(existing!.id, { firstName: firstName.trim(), lastName: lastName.trim(), role, departmentId: dept })
    },
    onSuccess: async () => { toast.success(isNew ? 'Utilisateur créé' : 'Utilisateur mis à jour'); await onSaved(); onClose() },
    onError: (e) => setErrors((current) => ({ ...current, ...getFieldErrors(e), form: getErrorMessage(e) })),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    const next: Record<string, string | null> = {
      firstName: validateRequired(firstName, 'Le prénom', 100),
      lastName: validateRequired(lastName, 'Le nom', 100),
    }
    if (isNew) {
      next.email = validateEmail(email)
      next.password = validatePassword(password)
    }
    setErrors(next)
    if (!hasErrors(next)) mutation.mutate()
  }

  return (
    <Modal open title={isNew ? 'Nouvel utilisateur' : `Modifier ${existing!.firstName} ${existing!.lastName}`} onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button type="submit" form="user-form" loading={mutation.isPending}>Enregistrer</Button></>}>
      <form id="user-form" onSubmit={submit} noValidate className="space-y-4">
        {isNew && (
          <Field label="Email" htmlFor="u-email" error={errors.email}><Input id="u-email" type="email" value={email} invalid={!!errors.email} onChange={(e) => setEmail(e.target.value)} /></Field>
        )}
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Prénom" htmlFor="u-first" error={errors.firstName}><Input id="u-first" value={firstName} onChange={(e) => setFirstName(e.target.value)} /></Field>
          <Field label="Nom" htmlFor="u-last" error={errors.lastName}><Input id="u-last" value={lastName} onChange={(e) => setLastName(e.target.value)} /></Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Rôle" htmlFor="u-role">
            <Select id="u-role" value={role} onChange={(e) => setRole(e.target.value as Role)}>{ROLES.map((r) => <option key={r} value={r}>{ROLE_LABELS[r]}</option>)}</Select>
          </Field>
          <Field label="Département" htmlFor="u-dept">
            <Select id="u-dept" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
              <option value="">Aucun</option>
              {departments.data?.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
            </Select>
          </Field>
        </div>
        {isNew && (
          <Field label="Mot de passe initial" htmlFor="u-pwd" error={errors.password} hint="10 caractères minimum, une lettre et un chiffre">
            <Input id="u-pwd" type="password" autoComplete="new-password" value={password} invalid={!!errors.password} onChange={(e) => setPassword(e.target.value)} />
          </Field>
        )}
        {errors.form && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{errors.form}</p>}
      </form>
    </Modal>
  )
}
