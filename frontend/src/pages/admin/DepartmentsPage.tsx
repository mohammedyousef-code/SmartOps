import { useMutation, useQueryClient } from '@tanstack/react-query'
import { FormEvent, useState } from 'react'
import { useDepartments } from '../../api/hooks'
import type { Department } from '../../api/types'
import { departmentsApi } from '../../api/users'
import { useToast } from '../../components/Toast'
import { Button, EmptyState, ErrorState, Field, Input, Modal, PageHeader, PageSpinner, TABLE, Textarea } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { validateRequired } from '../../lib/validation'

export default function DepartmentsPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useDepartments()
  const [editing, setEditing] = useState<Department | 'new' | null>(null)
  const [deleting, setDeleting] = useState<Department | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['departments'] })

  const remove = useMutation({
    mutationFn: (d: Department) => departmentsApi.remove(d.id),
    onSuccess: async () => { toast.success('Département supprimé'); setDeleting(null); await refresh() },
    onError: (e) => { toast.error(getErrorMessage(e)); setDeleting(null) },
  })

  return (
    <div>
      <PageHeader title="Départements" subtitle="Services de l'organisation, utilisés pour classer utilisateurs et tickets." actions={<Button onClick={() => setEditing('new')}>Nouveau département</Button>} />
      {query.isLoading && <PageSpinner />}
      {query.isError && <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />}
      {query.data?.length === 0 && <EmptyState title="Aucun département" />}
      {query.data && query.data.length > 0 && (
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Nom</th><th className={TABLE.th}>Description</th><th className={TABLE.th} /></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {query.data.map((d) => (
                <tr key={d.id} className={TABLE.row}>
                  <td className={`${TABLE.td} font-medium text-slate-900`}>{d.name}</td>
                  <td className={TABLE.td}>{d.description ?? '—'}</td>
                  <td className={`${TABLE.td} whitespace-nowrap text-right`}>
                    <Button variant="ghost" small onClick={() => setEditing(d)}>Modifier</Button>
                    <Button variant="ghost" small onClick={() => setDeleting(d)}>Supprimer</Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {editing && <DepartmentDialog target={editing} onClose={() => setEditing(null)} onSaved={refresh} />}
      <Modal open={!!deleting} title="Supprimer le département" onClose={() => setDeleting(null)}
        footer={<><Button variant="secondary" onClick={() => setDeleting(null)}>Annuler</Button><Button variant="danger" loading={remove.isPending} onClick={() => deleting && remove.mutate(deleting)}>Supprimer</Button></>}>
        <p className="text-sm text-slate-600">Supprimer « {deleting?.name} » ? Impossible si des utilisateurs y sont rattachés.</p>
      </Modal>
    </div>
  )
}

function DepartmentDialog({ target, onClose, onSaved }: { target: Department | 'new'; onClose: () => void; onSaved: () => Promise<void> }) {
  const existing = target === 'new' ? null : target
  const toast = useToast()
  const [name, setName] = useState(existing?.name ?? '')
  const [description, setDescription] = useState(existing?.description ?? '')
  const [error, setError] = useState<string | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => existing ? departmentsApi.update(existing.id, name.trim(), description.trim()) : departmentsApi.create(name.trim(), description.trim()),
    onSuccess: async () => { toast.success('Département enregistré'); await onSaved(); onClose() },
    onError: (e) => setFormError(getErrorMessage(e)),
  })
  function submit(event: FormEvent) {
    event.preventDefault()
    const validation = validateRequired(name, 'Le nom', 100)
    setError(validation)
    setFormError(null)
    if (!validation) mutation.mutate()
  }
  return (
    <Modal open title={existing ? 'Modifier le département' : 'Nouveau département'} onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button type="submit" form="dept-form" loading={mutation.isPending}>Enregistrer</Button></>}>
      <form id="dept-form" onSubmit={submit} noValidate className="space-y-4">
        <Field label="Nom" htmlFor="d-name" error={error}><Input id="d-name" value={name} invalid={!!error} onChange={(e) => setName(e.target.value)} /></Field>
        <Field label="Description" htmlFor="d-desc"><Textarea id="d-desc" rows={3} value={description} onChange={(e) => setDescription(e.target.value)} /></Field>
        {formError && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{formError}</p>}
      </form>
    </Modal>
  )
}
