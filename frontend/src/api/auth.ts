import { http } from './http'
import type { TokenResponse, UserSummary } from './types'

export const authApi = {
  login: (email: string, password: string) =>
    http.post<TokenResponse>('/auth/login', { email, password }).then((r) => r.data),
  refresh: (refreshToken: string) =>
    http.post<TokenResponse>('/auth/refresh', { refreshToken }).then((r) => r.data),
  logout: (refreshToken: string) => http.post('/auth/logout', { refreshToken }).then(() => undefined),
  me: () => http.get<UserSummary>('/auth/me').then((r) => r.data),
  requestPasswordReset: (email: string) => http.post('/auth/password-reset/request', { email }).then(() => undefined),
  confirmPasswordReset: (token: string, newPassword: string) =>
    http.post('/auth/password-reset/confirm', { token, newPassword }).then(() => undefined),
}
