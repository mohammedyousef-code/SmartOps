/**
 * Le refresh token est conservé dans sessionStorage (effacé à la fermeture de l'onglet) et l'access token
 * uniquement en mémoire. Compromis : plus sûr que localStorage face au vol persistant, sans changer le backend.
 */
const KEY = 'smartops.refreshToken'

export const tokenStorage = {
  getRefreshToken(): string | null {
    try {
      return sessionStorage.getItem(KEY)
    } catch {
      return null
    }
  },
  setRefreshToken(token: string): void {
    try {
      sessionStorage.setItem(KEY, token)
    } catch {
      /* stockage indisponible : la session ne survivra pas à un rechargement */
    }
  },
  clear(): void {
    try {
      sessionStorage.removeItem(KEY)
    } catch {
      /* ignoré */
    }
  },
}
