import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios'
import { tokenStorage } from '../auth/tokenStorage'
import type { TokenResponse } from './types'

export const API_URL: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'

export const http = axios.create({ baseURL: API_URL, timeout: 20000 })

let accessToken: string | null = null
let sessionExpiredHandler: (() => void) | null = null
let tokenRefreshedHandler: ((response: TokenResponse) => void) | null = null
let refreshInFlight: Promise<string> | null = null

export function setAccessToken(token: string | null): void {
  accessToken = token
}

export function onSessionExpired(handler: (() => void) | null): void {
  sessionExpiredHandler = handler
}

export function onTokenRefreshed(handler: ((response: TokenResponse) => void) | null): void {
  tokenRefreshedHandler = handler
}

/** Renouvelle l'access token. Appels simultanés fusionnés : un seul refresh (la rotation invaliderait les autres). */
async function refreshAccessToken(): Promise<string> {
  const refreshToken = tokenStorage.getRefreshToken()
  if (!refreshToken) throw new Error('Aucun refresh token')
  const { data } = await axios.post<TokenResponse>(`${API_URL}/auth/refresh`, { refreshToken })
  tokenStorage.setRefreshToken(data.refreshToken)
  accessToken = data.accessToken
  tokenRefreshedHandler?.(data)
  return data.accessToken
}

http.interceptors.request.use((config) => {
  if (accessToken) config.headers.Authorization = `Bearer ${accessToken}`
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined
    const url = original?.url ?? ''
    const isAuthCall = url.startsWith('/auth/login') || url.startsWith('/auth/refresh')
    if (error.response?.status === 401 && original && !original._retry && !isAuthCall && tokenStorage.getRefreshToken()) {
      original._retry = true
      try {
        refreshInFlight ??= refreshAccessToken().finally(() => {
          refreshInFlight = null
        })
        const token = await refreshInFlight
        original.headers.Authorization = `Bearer ${token}`
        return http(original)
      } catch {
        sessionExpiredHandler?.()
      }
    }
    return Promise.reject(error)
  },
)
