import { createContext, ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { authApi } from '../api/auth'
import { onSessionExpired, onTokenRefreshed, setAccessToken } from '../api/http'
import type { TokenResponse, UserSummary } from '../api/types'
import { tokenStorage } from './tokenStorage'

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

export interface AuthContextValue {
  user: UserSummary | null
  status: AuthStatus
  login: (email: string, password: string) => Promise<UserSummary>
  logout: () => Promise<void>
  updateUser: (user: UserSummary) => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [user, setUser] = useState<UserSummary | null>(null)
  const [status, setStatus] = useState<AuthStatus>('loading')

  const applySession = useCallback((session: TokenResponse) => {
    setAccessToken(session.accessToken)
    tokenStorage.setRefreshToken(session.refreshToken)
    setUser(session.user)
    setStatus('authenticated')
  }, [])

  const clearSession = useCallback(() => {
    setAccessToken(null)
    tokenStorage.clear()
    setUser(null)
    setStatus('anonymous')
    queryClient.clear()
  }, [queryClient])

  // Restauration de la session au chargement de la page (refresh token conservé dans l'onglet)
  useEffect(() => {
    const refreshToken = tokenStorage.getRefreshToken()
    if (!refreshToken) {
      setStatus('anonymous')
      return
    }
    let cancelled = false
    authApi
      .refresh(refreshToken)
      .then((session) => {
        if (!cancelled) applySession(session)
      })
      .catch(() => {
        if (!cancelled) clearSession()
      })
    return () => {
      cancelled = true
    }
  }, [applySession, clearSession])

  useEffect(() => {
    onSessionExpired(clearSession)
    onTokenRefreshed((session) => setUser(session.user))
    return () => {
      onSessionExpired(null)
      onTokenRefreshed(null)
    }
  }, [clearSession])

  const login = useCallback(
    async (email: string, password: string) => {
      const session = await authApi.login(email, password)
      applySession(session)
      return session.user
    },
    [applySession],
  )

  const logout = useCallback(async () => {
    const refreshToken = tokenStorage.getRefreshToken()
    try {
      if (refreshToken) await authApi.logout(refreshToken)
    } catch {
      /* la session locale est fermée dans tous les cas */
    }
    clearSession()
  }, [clearSession])

  const value = useMemo<AuthContextValue>(
    () => ({ user, status, login, logout, updateUser: setUser }),
    [user, status, login, logout],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth doit être utilisé dans un AuthProvider')
  return context
}
