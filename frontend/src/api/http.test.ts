import axios, { AxiosError, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { tokenStorage } from '../auth/tokenStorage'
import { http, onSessionExpired, setAccessToken } from './http'

const originalAdapter = http.defaults.adapter
let calls: string[]

function respond(config: InternalAxiosRequestConfig, status: number, data: unknown = {}): AxiosResponse {
  return { data, status, statusText: '', headers: {}, config }
}

beforeEach(() => {
  calls = []
  // Le serveur n'accepte que le token « new »
  http.defaults.adapter = async (config) => {
    calls.push(`${config.url} ${String(config.headers.Authorization)}`)
    if (config.headers.Authorization === 'Bearer new') return respond(config, 200, { ok: true })
    throw new AxiosError('unauthorized', 'ERR_BAD_REQUEST', config, null, respond(config, 401))
  }
})

afterEach(() => {
  http.defaults.adapter = originalAdapter
  setAccessToken(null)
  onSessionExpired(null)
  vi.restoreAllMocks()
})

describe('http client', () => {
  it('attaches the access token to every request', async () => {
    setAccessToken('new')
    const response = await http.get('/tickets')
    expect(response.status).toBe(200)
    expect(calls).toEqual(['/tickets Bearer new'])
  })

  it('refreshes once and replays a request that failed with 401', async () => {
    setAccessToken('old')
    tokenStorage.setRefreshToken('refresh-1')
    const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'new', refreshToken: 'refresh-2', user: { id: 1 } } })

    const response = await http.get('/tickets')

    expect(response.data).toEqual({ ok: true })
    expect(post).toHaveBeenCalledTimes(1)
    expect(tokenStorage.getRefreshToken()).toBe('refresh-2')
    expect(calls).toEqual(['/tickets Bearer old', '/tickets Bearer new'])
  })

  it('merges concurrent refreshes into a single call (refresh tokens are rotated)', async () => {
    setAccessToken('old')
    tokenStorage.setRefreshToken('refresh-1')
    const post = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'new', refreshToken: 'refresh-2', user: { id: 1 } } })

    const results = await Promise.all([http.get('/tickets'), http.get('/stats/overview'), http.get('/notifications/me')])

    expect(results.every((r) => r.status === 200)).toBe(true)
    expect(post).toHaveBeenCalledTimes(1)
  })

  it('ends the session when the refresh fails', async () => {
    setAccessToken('old')
    tokenStorage.setRefreshToken('refresh-1')
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('refresh refusé'))
    const expired = vi.fn()
    onSessionExpired(expired)

    await expect(http.get('/tickets')).rejects.toBeInstanceOf(AxiosError)
    expect(expired).toHaveBeenCalledTimes(1)
  })

  it('does not try to refresh without a refresh token', async () => {
    setAccessToken('old')
    const post = vi.spyOn(axios, 'post')
    await expect(http.get('/tickets')).rejects.toBeInstanceOf(AxiosError)
    expect(post).not.toHaveBeenCalled()
  })

  it('does not loop on failed logins', async () => {
    tokenStorage.setRefreshToken('refresh-1')
    const post = vi.spyOn(axios, 'post')
    await expect(http.post('/auth/login', {})).rejects.toBeInstanceOf(AxiosError)
    expect(post).not.toHaveBeenCalled()
  })
})
