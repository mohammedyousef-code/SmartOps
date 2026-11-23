import { FormEvent, useState } from 'react'
import { Link } from 'react-router-dom'
import { authApi } from '../../api/auth'
import { Button, Field, Input } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { validateEmail } from '../../lib/validation'
import { AuthShell } from './AuthShell'

export default function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [serverError, setServerError] = useState<string | null>(null)
  const [done, setDone] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    const validation = validateEmail(email)
    setError(validation)
    setServerError(null)
    if (validation) return
    setSubmitting(true)
    try {
      await authApi.requestPasswordReset(email.trim())
      setDone(true)
    } catch (e) {
      setServerError(getErrorMessage(e))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell title="Mot de passe oublié" subtitle="Saisissez votre adresse email pour recevoir un lien de réinitialisation.">
      {done ? (
        <div role="status" className="space-y-4 text-sm text-slate-700">
          <p className="rounded-lg bg-emerald-50 p-3 text-emerald-800">
            Si un compte correspond à cette adresse, un email contenant un lien valable 30 minutes vient d'être envoyé.
          </p>
          <Link className="text-brand-600 hover:underline" to="/login">← Retour à la connexion</Link>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          <Field label="Adresse email" htmlFor="email" error={error}>
            <Input id="email" type="email" value={email} invalid={!!error} onChange={(e) => setEmail(e.target.value)} />
          </Field>
          {serverError && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{serverError}</p>}
          <Button type="submit" className="w-full" loading={submitting}>Envoyer le lien</Button>
          <p className="text-center text-sm"><Link className="text-brand-600 hover:underline" to="/login">← Retour à la connexion</Link></p>
        </form>
      )}
    </AuthShell>
  )
}
