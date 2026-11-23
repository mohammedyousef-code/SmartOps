import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FormEvent, useState } from 'react'
import { useDepartmentNames, useSkills } from '../../api/hooks'
import type { Availability, Technician } from '../../api/types'
import { skillsApi, techniciansApi } from '../../api/users'
import { useToast } from '../../components/Toast'
import { Badge, Button, Card, EmptyState, ErrorState, Field, Input, Modal, PageHeader, PageSpinner, Select, TABLE } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { AVAILABILITY_LABELS } from '../../lib/format'

const AVAILABILITIES = Object.keys(AVAILABILITY_LABELS) as Availability[]

export default function TechniciansPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const departmentNames = useDepartmentNames()
  const skills = useSkills()
  const query = useQuery({ queryKey: ['technicians'], queryFn: () => techniciansApi.list() })
  const [editing, setEditing] = useState<Technician | null>(null)
  const [code, setCode] = useState('')
  const [label, setLabel] = useState('')
  const [skillError, setSkillError] = useState<string | null>(null)

  const addSkill = useMutation({
    mutationFn: () => skillsApi.create(code.trim().toUpperCase(), label.trim()),
    onSuccess: async () => { toast.success('Compétence ajoutée'); setCode(''); setLabel(''); await queryClient.invalidateQueries({ queryKey: ['skills'] }) },
    onError: (e) => setSkillError(getErrorMessage(e)),
  })

  function submitSkill(event: FormEvent) {
    event.preventDefault()
    if (!/^[A-Za-z][A-Za-z_]{1,49}$/.test(code.trim()) || !label.trim()) {
      setSkillError('Code (lettres et underscores, ex. NETWORK_SECURITY) et libellé obligatoires')
      return
    }
    setSkillError(null)
    addSkill.mutate()
  }

  return (
    <div className="space-y-6">
      <PageHeader title="Techniciens" subtitle="Compétences, disponibilité et charge maximale — base du classement d'assignation." />
      {query.isLoading && <PageSpinner />}
      {query.isError && <ErrorState message={getErrorMessage(query.error)} onRetry={() => void query.refetch()} />}
      {query.data?.length === 0 && <EmptyState title="Aucun technicien actif" hint="Créez un utilisateur avec le rôle Technicien." />}
      {query.data && query.data.length > 0 && (
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Technicien</th><th className={TABLE.th}>Département</th><th className={TABLE.th}>Disponibilité</th><th className={TABLE.th}>Charge max.</th><th className={TABLE.th}>Compétences</th><th className={TABLE.th} /></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {query.data.map((t) => (
                <tr key={t.userId} className={TABLE.row}>
                  <td className={TABLE.td}><p className="font-medium text-slate-900">{t.firstName} {t.lastName}</p><p className="text-xs text-slate-500">{t.email}</p></td>
                  <td className={TABLE.td}>{t.departmentId ? departmentNames[String(t.departmentId)] ?? `#${t.departmentId}` : '—'}</td>
                  <td className={TABLE.td}>{AVAILABILITY_LABELS[t.availability]}</td>
                  <td className={TABLE.td}>{t.maxConcurrentTickets}</td>
                  <td className={TABLE.td}><div className="flex flex-wrap gap-1">{t.skills.map((s) => <Badge key={s} className="bg-slate-100 text-slate-700">{s}</Badge>)}</div></td>
                  <td className={`${TABLE.td} text-right`}><Button variant="ghost" small onClick={() => setEditing(t)}>Modifier</Button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <Card title="Catalogue de compétences">
        <div className="mb-4 flex flex-wrap gap-1">{skills.data?.map((s) => <Badge key={s.id} className="bg-brand-50 text-brand-700">{s.code}</Badge>)}</div>
        <form onSubmit={submitSkill} noValidate className="grid gap-3 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
          <Field label="Code" htmlFor="skill-code"><Input id="skill-code" placeholder="NETWORK_SECURITY" value={code} onChange={(e) => setCode(e.target.value)} /></Field>
          <Field label="Libellé" htmlFor="skill-label"><Input id="skill-label" placeholder="Sécurité réseau" value={label} onChange={(e) => setLabel(e.target.value)} /></Field>
          <Button type="submit" loading={addSkill.isPending}>Ajouter</Button>
        </form>
        {skillError && <p role="alert" className="mt-2 text-sm text-red-600">{skillError}</p>}
      </Card>

      {editing && <ProfileDialog technician={editing} onClose={() => setEditing(null)} onSaved={() => queryClient.invalidateQueries({ queryKey: ['technicians'] })} />}
    </div>
  )
}

function ProfileDialog({ technician, onClose, onSaved }: { technician: Technician; onClose: () => void; onSaved: () => Promise<void> }) {
  const toast = useToast()
  const skills = useSkills()
  const [availability, setAvailability] = useState<Availability>(technician.availability)
  const [max, setMax] = useState(String(technician.maxConcurrentTickets))
  const [selected, setSelected] = useState<string[]>(technician.skills)
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: () => techniciansApi.updateProfile(technician.userId, { availability, maxConcurrentTickets: Number(max), skillCodes: selected }),
    onSuccess: async () => { toast.success('Profil technicien mis à jour'); await onSaved(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })
  function submit() {
    const n = Number(max)
    if (!Number.isInteger(n) || n < 1 || n > 50) { setError('La charge maximale doit être comprise entre 1 et 50'); return }
    setError(null)
    mutation.mutate()
  }
  const toggle = (code: string) => setSelected((current) => current.includes(code) ? current.filter((c) => c !== code) : [...current, code])

  return (
    <Modal open title={`${technician.firstName} ${technician.lastName}`} onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button loading={mutation.isPending} onClick={submit}>Enregistrer</Button></>}>
      <div className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Disponibilité" htmlFor="p-avail"><Select id="p-avail" value={availability} onChange={(e) => setAvailability(e.target.value as Availability)}>{AVAILABILITIES.map((a) => <option key={a} value={a}>{AVAILABILITY_LABELS[a]}</option>)}</Select></Field>
          <Field label="Tickets simultanés max." htmlFor="p-max"><Input id="p-max" inputMode="numeric" value={max} onChange={(e) => setMax(e.target.value)} /></Field>
        </div>
        <fieldset>
          <legend className="mb-2 text-sm font-medium text-slate-700">Compétences</legend>
          <div className="grid gap-2 sm:grid-cols-2">
            {skills.data?.map((s) => (
              <label key={s.id} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={selected.includes(s.code)} onChange={() => toggle(s.code)} />{s.label}</label>
            ))}
          </div>
        </fieldset>
        {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{error}</p>}
      </div>
    </Modal>
  )
}
