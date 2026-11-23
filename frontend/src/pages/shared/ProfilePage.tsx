import { FormEvent, useState } from 'react'
import { usersApi } from '../../api/users'
import { useAuth } from '../../auth/AuthContext'
import { ROLE_LABELS } from '../../auth/roles'
import { useToast } from '../../components/Toast'
import { Button, Card, Field, Input, PageHeader } from '../../components/ui'
import { getErrorMessage } from '../../lib/errors'
import { validatePassword, validateRequired } from '../../lib/validation'

export default function ProfilePage() {
  const { user, updateUser } = useAuth()
  const toast = useToast()
  const [firstName, setFirstName] = useState(user?.firstName ?? '')
  const [lastName, setLastName] = useState(user?.lastName ?? '')
  const [nameErrors, setNameErrors] = useState<{ firstName?: string | null; lastName?: string | null }>({})
  const [savingName, setSavingName] = useState(false)

  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [pwdErrors, setPwdErrors] = useState<{ current?: string | null; next?: string | null }>({})
  const [savingPwd, setSavingPwd] = useState(false)

  if (!user) return null

  async function saveName(event: FormEvent) {
    event.preventDefault()
    const errors = { firstName: validateRequired(firstName, 'Le prénom', 100), lastName: validateRequired(lastName, 'Le nom', 100) }
    setNameErrors(errors)
    if (errors.firstName || errors.lastName) return
    setSavingName(true)
    try {
      await usersApi.updateMe(firstName.trim(), lastName.trim())
      updateUser({ ...user!, firstName: firstName.trim(), lastName: lastName.trim() })
      toast.success('Profil mis à jour')
    } catch (e) {
      toast.error(getErrorMessage(e))
    } finally {
      setSavingName(false)
    }
  }

  async function savePassword(event: FormEvent) {
    event.preventDefault()
    const errors = { current: currentPassword ? null : 'Le mot de passe actuel est obligatoire', next: validatePassword(newPassword) }
    setPwdErrors(errors)
    if (errors.current || errors.next) return
    setSavingPwd(true)
    try {
      await usersApi.changePassword(currentPassword, newPassword)
      setCurrentPassword('')
      setNewPassword('')
      toast.success('Mot de passe modifié. Vos autres sessions ont été fermées ; reconnectez-vous si nécessaire.')
    } catch (e) {
      toast.error(getErrorMessage(e))
    } finally {
      setSavingPwd(false)
    }
  }

  return (
    <div className="max-w-2xl space-y-6">
      <PageHeader title="Mon profil" subtitle={`${user.email} · ${ROLE_LABELS[user.role]}`} />
      <Card title="Informations personnelles">
        <form onSubmit={saveName} noValidate className="space-y-4">
          <Field label="Prénom" htmlFor="firstName" error={nameErrors.firstName}>
            <Input id="firstName" value={firstName} onChange={(e) => setFirstName(e.target.value)} />
          </Field>
          <Field label="Nom" htmlFor="lastName" error={nameErrors.lastName}>
            <Input id="lastName" value={lastName} onChange={(e) => setLastName(e.target.value)} />
          </Field>
          <Button type="submit" loading={savingName}>Enregistrer</Button>
        </form>
      </Card>
      <Card title="Changer le mot de passe">
        <form onSubmit={savePassword} noValidate className="space-y-4">
          <Field label="Mot de passe actuel" htmlFor="currentPassword" error={pwdErrors.current}>
            <Input id="currentPassword" type="password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} />
          </Field>
          <Field label="Nouveau mot de passe" htmlFor="newPassword" error={pwdErrors.next} hint="10 caractères minimum, une lettre et un chiffre">
            <Input id="newPassword" type="password" autoComplete="new-password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} />
          </Field>
          <Button type="submit" loading={savingPwd}>Modifier le mot de passe</Button>
        </form>
      </Card>
    </div>
  )
}
