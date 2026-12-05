import { useMutation } from '@tanstack/react-query'
import { FormEvent, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useCategories, useDepartments } from '../../api/hooks'
import { aiApi } from '../../api/ai'
import { ticketsApi } from '../../api/tickets'
import type { Priority } from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { useToast } from '../../components/Toast'
import { Button, Card, Field, Input, PageHeader, Select, Textarea } from '../../components/ui'
import { getErrorMessage, getFieldErrors, isServiceUnavailable } from '../../lib/errors'
import { PRIORITY_LABELS } from '../../lib/format'
import { hasErrors, validateRequired } from '../../lib/validation'

const MAX_FILE_BYTES = 10 * 1024 * 1024

export default function CreateTicketPage() {
  const { user } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const categories = useCategories()
  const departments = useDepartments()

  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [departmentId, setDepartmentId] = useState(user?.departmentId ? String(user.departmentId) : '')
  const [priority, setPriority] = useState<Priority>('MEDIUM')
  const [files, setFiles] = useState<File[]>([])
  const [errors, setErrors] = useState<Record<string, string | null>>({})
  const [aiNote, setAiNote] = useState<string | null>(null)
  const [aiLoading, setAiLoading] = useState(false)

  const mutation = useMutation({
    mutationFn: async () => {
      const ticket = await ticketsApi.create({
        title: title.trim(),
        description: description.trim(),
        categoryId: Number(categoryId),
        departmentId: departmentId ? Number(departmentId) : null,
        priority,
      })
      // Les pièces jointes sont envoyées après la création ; un échec n'annule pas le ticket
      const failed: string[] = []
      for (const file of files) {
        try { await ticketsApi.upload(ticket.id, file) } catch { failed.push(file.name) }
      }
      return { ticket, failed }
    },
    onSuccess: ({ ticket, failed }) => {
      toast.success(`Ticket ${ticket.reference} créé`)
      if (failed.length > 0) toast.error(`Pièces jointes non envoyées : ${failed.join(', ')}`)
      navigate(`/tickets/${ticket.id}`)
    },
    onError: (e) => setErrors((current) => ({ ...current, ...getFieldErrors(e), form: getErrorMessage(e) })),
  })

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    const next = {
      title: validateRequired(title, 'Le titre', 200),
      description: validateRequired(description, 'La description', 5000),
      categoryId: categoryId ? null : 'La catégorie est obligatoire',
    }
    setErrors(next)
    if (hasErrors(next)) return
    mutation.mutate()
  }

  async function suggest() {
    const text = `${title}\n${description}`.trim()
    if (text.length < 3) {
      toast.error("Décrivez d'abord votre problème (titre et description)")
      return
    }
    setAiLoading(true)
    setAiNote(null)
    try {
      const result = await aiApi.classify(text)
      const category = categories.data?.find((c) => c.code === result.category)
      if (category) {
        setCategoryId(String(category.id))
        setErrors((current) => ({ ...current, categoryId: null }))
      }
      const department = departments.data?.find((d) => d.name.toLowerCase() === result.department.toLowerCase())
      if (department) setDepartmentId(String(department.id))
      setPriority(result.priority)
      setAiNote(
        `${result.source === 'LLM' ? "Suggestion de l'IA" : 'Suggestion automatique (mode règles)'} : ` +
          `${category?.name ?? result.category}, priorité ${PRIORITY_LABELS[result.priority].toLowerCase()}. Vous pouvez la modifier.`,
      )
    } catch (e) {
      toast.error(isServiceUnavailable(e)
        ? "L'assistant de classification est indisponible : remplissez le formulaire manuellement."
        : getErrorMessage(e))
    } finally {
      setAiLoading(false)
    }
  }

  function onFiles(selected: FileList | null) {
    if (!selected) return
    const accepted: File[] = []
    for (const file of Array.from(selected)) {
      if (file.size > MAX_FILE_BYTES) toast.error(`${file.name} dépasse 10 Mo`)
      else accepted.push(file)
    }
    setFiles((current) => [...current, ...accepted])
  }

  return (
    <div className="max-w-3xl">
      <PageHeader title="Nouveau ticket" subtitle="Décrivez votre problème avec vos mots : un technicien sera assigné rapidement." />
      <Card>
        <form onSubmit={onSubmit} noValidate className="space-y-5">
          <Field label="Titre" htmlFor="title" error={errors.title}>
            <Input id="title" value={title} maxLength={200} invalid={!!errors.title} onChange={(e) => setTitle(e.target.value)} />
          </Field>
          <Field label="Description" htmlFor="description" error={errors.description} hint="Que se passe-t-il ? Depuis quand ? Où ?">
            <Textarea id="description" rows={6} value={description} invalid={!!errors.description} onChange={(e) => setDescription(e.target.value)} />
          </Field>
          <div className="flex flex-wrap items-center gap-3">
            <Button variant="secondary" small loading={aiLoading} onClick={() => void suggest()}>Suggérer avec l'IA</Button>
            <span className="text-xs text-slate-500">Propose une catégorie et une priorité d'après votre description (modifiable).</span>
          </div>
          {aiNote && <p role="status" className="rounded-lg bg-brand-50 p-3 text-sm text-brand-800">{aiNote}</p>}
          <div className="grid gap-4 sm:grid-cols-3">
            <Field label="Catégorie" htmlFor="category" error={errors.categoryId}>
              <Select id="category" value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
                <option value="">Choisir…</option>
                {categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </Select>
            </Field>
            <Field label="Département" htmlFor="department">
              <Select id="department" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
                <option value="">Non précisé</option>
                {departments.data?.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
              </Select>
            </Field>
            <Field label="Priorité" htmlFor="priority">
              <Select id="priority" value={priority} onChange={(e) => setPriority(e.target.value as Priority)}>
                {(Object.keys(PRIORITY_LABELS) as Priority[]).map((p) => <option key={p} value={p}>{PRIORITY_LABELS[p]}</option>)}
              </Select>
            </Field>
          </div>
          <Field label="Pièces jointes" htmlFor="files" hint="png, jpg, gif, pdf, txt, log — 10 Mo maximum par fichier">
            <input id="files" type="file" multiple accept=".png,.jpg,.jpeg,.gif,.pdf,.txt,.log" onChange={(e) => { onFiles(e.target.files); e.target.value = '' }} className="block w-full text-sm" />
          </Field>
          {files.length > 0 && (
            <ul className="space-y-1 text-sm">
              {files.map((file, index) => (
                <li key={`${file.name}-${index}`} className="flex items-center justify-between rounded bg-slate-50 px-3 py-1.5">
                  <span className="truncate">{file.name}</span>
                  <button type="button" className="text-xs text-red-600 hover:underline" onClick={() => setFiles((current) => current.filter((_, i) => i !== index))}>Retirer</button>
                </li>
              ))}
            </ul>
          )}
          {errors.form && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{errors.form}</p>}
          <div className="flex gap-2">
            <Button type="submit" loading={mutation.isPending}>Créer le ticket</Button>
            <Button variant="secondary" onClick={() => navigate(-1)}>Annuler</Button>
          </div>
        </form>
      </Card>
    </div>
  )
}
