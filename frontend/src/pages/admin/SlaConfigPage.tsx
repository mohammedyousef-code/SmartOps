import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FormEvent, useState } from 'react'
import { useCategories, useSkills } from '../../api/hooks'
import { categoriesApi, slaApi } from '../../api/tickets'
import type { Category, Priority, SlaPolicy } from '../../api/types'
import { useToast } from '../../components/Toast'
import { Badge, Button, Card, ErrorState, Field, Input, Modal, PageHeader, PageSpinner, Select, TABLE } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { PRIORITY_LABELS, formatDuration } from '../../lib/format'

export default function SlaConfigPage() {
  const queryClient = useQueryClient()
  const policies = useQuery({ queryKey: ['sla-policies'], queryFn: slaApi.list })
  const categories = useCategories()
  const [editingCategory, setEditingCategory] = useState<Category | 'new' | null>(null)

  return (
    <div className="space-y-6">
      <PageHeader title="SLA & catégories" subtitle="Délais de réponse et de résolution par priorité ; catégories de tickets." />
      <Card title="Politiques SLA" >
        <p className="mb-3 text-sm text-slate-500">Les nouvelles valeurs s'appliquent aux nouveaux tickets et aux changements de priorité.</p>
        {policies.isLoading && <PageSpinner />}
        {policies.isError && <ErrorState message={getErrorMessage(policies.error)} onRetry={() => void policies.refetch()} />}
        {policies.data && (
          <div className={TABLE.wrapper}>
            <table className={TABLE.table}>
              <thead className={TABLE.head}><tr><th className={TABLE.th}>Priorité</th><th className={TABLE.th}>Réponse (min)</th><th className={TABLE.th}>Résolution (min)</th><th className={TABLE.th}>Alerte (%)</th><th className={TABLE.th} /></tr></thead>
              <tbody className="divide-y divide-slate-100">
                {policies.data.map((p) => <PolicyRow key={p.priority} policy={p} onSaved={() => queryClient.invalidateQueries({ queryKey: ['sla-policies'] })} />)}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card title="Catégories" actions={<Button small onClick={() => setEditingCategory('new')}>Nouvelle catégorie</Button>}>
        <div className={TABLE.wrapper}>
          <table className={TABLE.table}>
            <thead className={TABLE.head}><tr><th className={TABLE.th}>Code</th><th className={TABLE.th}>Nom</th><th className={TABLE.th}>Compétence requise</th><th className={TABLE.th}>État</th><th className={TABLE.th} /></tr></thead>
            <tbody className="divide-y divide-slate-100">
              {categories.data?.map((c) => (
                <tr key={c.id} className={TABLE.row}>
                  <td className={`${TABLE.td} font-mono text-xs`}>{c.code}</td>
                  <td className={TABLE.td}>{c.name}</td>
                  <td className={TABLE.td}>{c.requiredSkillCode ?? '—'}</td>
                  <td className={TABLE.td}>{c.active ? <Badge className="bg-emerald-100 text-emerald-800">Active</Badge> : <Badge className="bg-slate-200 text-slate-600">Désactivée</Badge>}</td>
                  <td className={`${TABLE.td} text-right`}><Button variant="ghost" small onClick={() => setEditingCategory(c)}>Modifier</Button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>

      {editingCategory && <CategoryDialog target={editingCategory} onClose={() => setEditingCategory(null)} onSaved={() => queryClient.invalidateQueries({ queryKey: ['categories'] })} />}
    </div>
  )
}

function PolicyRow({ policy, onSaved }: { policy: SlaPolicy; onSaved: () => Promise<void> }) {
  const toast = useToast()
  const [response, setResponse] = useState(String(policy.responseMinutes))
  const [resolution, setResolution] = useState(String(policy.resolutionMinutes))
  const [warning, setWarning] = useState(String(policy.warningThresholdPct))
  const [error, setError] = useState<string | null>(null)
  const dirty = response !== String(policy.responseMinutes) || resolution !== String(policy.resolutionMinutes) || warning !== String(policy.warningThresholdPct)

  const mutation = useMutation({
    mutationFn: () => slaApi.update(policy.priority as Priority, { responseMinutes: Number(response), resolutionMinutes: Number(resolution), warningThresholdPct: Number(warning) }),
    onSuccess: async () => { toast.success(`SLA ${PRIORITY_LABELS[policy.priority]} enregistré`); await onSaved() },
    onError: (e) => setError(getErrorMessage(e)),
  })

  function save() {
    const r = Number(response), s = Number(resolution), w = Number(warning)
    if (![r, s, w].every(Number.isInteger) || r < 1 || s < r || w < 50 || w > 99) {
      setError('Réponse ≥ 1, résolution ≥ réponse, alerte entre 50 et 99')
      return
    }
    setError(null)
    mutation.mutate()
  }

  return (
    <tr className={TABLE.row}>
      <td className={`${TABLE.td} font-medium`}>{PRIORITY_LABELS[policy.priority]}</td>
      <td className={TABLE.td}><Input aria-label={`Réponse ${policy.priority}`} className="w-28" inputMode="numeric" value={response} onChange={(e) => setResponse(e.target.value)} /><p className="mt-1 text-xs text-slate-400">{formatDuration(Number(response))}</p></td>
      <td className={TABLE.td}><Input aria-label={`Résolution ${policy.priority}`} className="w-28" inputMode="numeric" value={resolution} onChange={(e) => setResolution(e.target.value)} /><p className="mt-1 text-xs text-slate-400">{formatDuration(Number(resolution))}</p></td>
      <td className={TABLE.td}><Input aria-label={`Alerte ${policy.priority}`} className="w-20" inputMode="numeric" value={warning} onChange={(e) => setWarning(e.target.value)} /></td>
      <td className={`${TABLE.td} text-right`}>
        <Button small disabled={!dirty} loading={mutation.isPending} onClick={save}>Enregistrer</Button>
        {error && <p role="alert" className="mt-1 max-w-48 text-xs text-red-600">{error}</p>}
      </td>
    </tr>
  )
}

function CategoryDialog({ target, onClose, onSaved }: { target: Category | 'new'; onClose: () => void; onSaved: () => Promise<void> }) {
  const existing = target === 'new' ? null : target
  const toast = useToast()
  const skills = useSkills()
  const [code, setCode] = useState(existing?.code ?? '')
  const [name, setName] = useState(existing?.name ?? '')
  const [skill, setSkill] = useState(existing?.requiredSkillCode ?? '')
  const [active, setActive] = useState(existing?.active ?? true)
  const [error, setError] = useState<string | null>(null)

  const mutation = useMutation({
    mutationFn: () => {
      const body = { code: code.trim().toUpperCase(), name: name.trim(), requiredSkillCode: skill || null, active }
      return existing ? categoriesApi.update(existing.id, body) : categoriesApi.create(body)
    },
    onSuccess: async () => { toast.success('Catégorie enregistrée'); await onSaved(); onClose() },
    onError: (e) => setError(getErrorMessage(e)),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!/^[A-Za-z][A-Za-z_]{1,49}$/.test(code.trim()) || !name.trim()) {
      setError('Code (majuscules et underscores) et nom obligatoires')
      return
    }
    setError(null)
    mutation.mutate()
  }

  return (
    <Modal open title={existing ? 'Modifier la catégorie' : 'Nouvelle catégorie'} onClose={onClose}
      footer={<><Button variant="secondary" onClick={onClose}>Annuler</Button><Button type="submit" form="cat-form" loading={mutation.isPending}>Enregistrer</Button></>}>
      <form id="cat-form" onSubmit={submit} noValidate className="space-y-4">
        <Field label="Code" htmlFor="c-code" hint={existing ? 'Le code est figé (il apparaît dans les événements)' : 'Ex. SECURITY_INCIDENT'}>
          <Input id="c-code" value={code} disabled={!!existing} onChange={(e) => setCode(e.target.value)} />
        </Field>
        <Field label="Nom" htmlFor="c-name"><Input id="c-name" value={name} onChange={(e) => setName(e.target.value)} /></Field>
        <Field label="Compétence requise (assignation)" htmlFor="c-skill">
          <Select id="c-skill" value={skill} onChange={(e) => setSkill(e.target.value)}>
            <option value="">Aucune</option>
            {skills.data?.map((s) => <option key={s.id} value={s.code}>{s.label}</option>)}
          </Select>
        </Field>
        <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} />Catégorie active</label>
        {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{error}</p>}
      </form>
    </Modal>
  )
}
