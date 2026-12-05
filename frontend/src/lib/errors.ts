import { isAxiosError } from 'axios'

interface ProblemDetail {
  title?: string
  detail?: string
  status?: number
  errors?: Record<string, string>
}

export function getErrorMessage(error: unknown): string {
  if (isAxiosError(error)) {
    if (!error.response) return 'Impossible de joindre le serveur. Vérifiez votre connexion.'
    const problem = error.response.data as ProblemDetail | undefined
    if (problem?.detail) return problem.detail
    if (error.response.status === 429) return 'Trop de requêtes. Patientez quelques secondes.'
    if (error.response.status === 403) return "Vous n'avez pas les droits nécessaires."
    if (error.response.status === 401) return 'Session expirée ou identifiants invalides.'
    return `Erreur ${error.response.status}`
  }
  return error instanceof Error ? error.message : 'Une erreur inattendue est survenue.'
}

export function getFieldErrors(error: unknown): Record<string, string> {
  if (isAxiosError(error)) {
    const problem = error.response?.data as ProblemDetail | undefined
    return problem?.errors ?? {}
  }
  return {}
}

/** Service aval indisponible (503 de la gateway) ou serveur injoignable. */
export function isServiceUnavailable(error: unknown): boolean {
  return isAxiosError(error) && (!error.response || error.response.status === 503)
}

export function isNotFound(error: unknown): boolean {
  return isAxiosError(error) && error.response?.status === 404
}
