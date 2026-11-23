import { FormEvent, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { authApi } from '../../api/auth'
import { Button, Field, Input } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { validatePassword } from '../../lib/validation'
import { AuthShell } from './AuthShell'

export default function ResetPasswordPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [errors, setErrors] = useState<{ password?: string | null; confirm?: string | null }>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const [done, setDone] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  if (!token) {
    return (
      <AuthShell title="Lien invalide">
        <p className="text-sm text-slate-600">Ce lien de réinitialisation est incomplet. Demandez-en un nouveau.</p>
        <Link className="mt-4 inline-block text-sm text-brand-600 hover:underline" to="/forgot-password">Demander un nouveau lien</Link>
      </AuthShell>
    )
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    const next = { password: validatePassword(password), confirm: password === confirm ? null : 'Les mots de passe ne correspondent pas' }
    setErrors(next)
    setServerError(null)
    if (next.password || next.confirm) return
    setSubmitting(true)
    try {
      await authApi.confirmPasswordReset(token, password)
      setDone(true)
    } catch (e) {
      setServerError(getErrorMessage(e))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell title="Nouveau mot de passe" subtitle="10 caractères minimum, avec au moins une lettre et un chiffre.">
      {done ? (
        <div role="status" className="space-y-4 text-sm">
          <p className="rounded-lg bg-emerald-50 p-3 text-emerald-800">Mot de passe modifié. Vos autres sessions ont été fermées.</p>
          <Link className="text-brand-600 hover:underline" to="/login">Se connecter</Link>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          <Field label="Nouveau mot de passe" htmlFor="password" error={errors.password}>
            <Input id="password" type="password" autoComplete="new-password" value={password} invalid={!!errors.password} onChange={(e) => setPassword(e.target.value)} />
          </Field>
          <Field label="Confirmation" htmlFor="confirm" error={errors.confirm}>
            <Input id="confirm" type="password" autoComplete="new-password" value={confirm} invalid={!!errors.confirm} onChange={(e) => setConfirm(e.target.value)} />
          </Field>
          {serverError && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{serverError}</p>}
          <Button type="submit" className="w-full" loading={submitting}>Enregistrer</Button>
        </form>
      )}
    </AuthShell>
  )
}
