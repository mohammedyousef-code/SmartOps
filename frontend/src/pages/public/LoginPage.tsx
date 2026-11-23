import { FormEvent, useState } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import { homePathFor } from '../../auth/roles'
import { Button, Field, Input } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { validateEmail } from '../../lib/validation'
import { AuthShell } from './AuthShell'

export default function LoginPage() {
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<{ email?: string | null; password?: string | null }>({})
  const [serverError, setServerError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (user) return <Navigate to={homePathFor(user.role)} replace />

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    const next = { email: validateEmail(email), password: password ? null : 'Le mot de passe est obligatoire' }
    setErrors(next)
    setServerError(null)
    if (next.email || next.password) return
    setSubmitting(true)
    try {
      const loggedIn = await login(email.trim(), password)
      const from = (location.state as { from?: string } | null)?.from
      navigate(from && from !== '/login' ? from : homePathFor(loggedIn.role), { replace: true })
    } catch (error) {
      setServerError(getErrorMessage(error))
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell title="Connexion" subtitle="Accédez à votre espace de gestion des incidents.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        <Field label="Adresse email" htmlFor="email" error={errors.email}>
          <Input id="email" type="email" autoComplete="username" value={email} invalid={!!errors.email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Mot de passe" htmlFor="password" error={errors.password}>
          <Input id="password" type="password" autoComplete="current-password" value={password} invalid={!!errors.password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        {serverError && <p role="alert" className="rounded-lg bg-red-50 p-3 text-sm text-red-700">{serverError}</p>}
        <Button type="submit" className="w-full" loading={submitting}>Se connecter</Button>
        <p className="text-center text-sm">
          <Link className="text-brand-600 hover:underline" to="/forgot-password">Mot de passe oublié ?</Link>
        </p>
      </form>
    </AuthShell>
  )
}
