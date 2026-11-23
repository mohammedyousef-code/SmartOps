const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function validateEmail(value: string): string | null {
  if (!value.trim()) return "L'email est obligatoire"
  return EMAIL.test(value.trim()) ? null : 'Email invalide'
}

/** Même règle que le backend : 10 caractères minimum, une lettre et un chiffre. */
export function validatePassword(value: string): string | null {
  if (!value) return 'Le mot de passe est obligatoire'
  if (value.length < 10) return 'Au moins 10 caractères'
  if (!/[A-Za-z]/.test(value) || !/\d/.test(value)) return 'Doit contenir une lettre et un chiffre'
  return null
}

export function validateRequired(value: string, label: string, max = 255): string | null {
  if (!value.trim()) return `${label} est obligatoire`
  return value.length > max ? `${label} : ${max} caractères maximum` : null
}

export function hasErrors(errors: Record<string, string | null | undefined>): boolean {
  return Object.values(errors).some(Boolean)
}
