import { AxiosError, AxiosResponse } from 'axios'
import { describe, expect, it } from 'vitest'
import { getErrorMessage, getFieldErrors, isNotFound, isServiceUnavailable } from './errors'

function axiosError(status: number | null, data: unknown = {}): AxiosError {
  const response = status === null ? undefined : ({ status, statusText: '', headers: {}, config: {}, data } as AxiosResponse)
  return new AxiosError('boom', 'ERR', undefined, undefined, response)
}

describe('getErrorMessage', () => {
  it('prefers the detail of a problem+json body', () => {
    expect(getErrorMessage(axiosError(409, { detail: 'Un compte existe déjà avec cet email' }))).toBe('Un compte existe déjà avec cet email')
  })
  it('falls back to a message by status', () => {
    expect(getErrorMessage(axiosError(403))).toBe("Vous n'avez pas les droits nécessaires.")
    expect(getErrorMessage(axiosError(429))).toBe('Trop de requêtes. Patientez quelques secondes.')
    expect(getErrorMessage(axiosError(500))).toBe('Erreur 500')
  })
  it('explains a network failure', () => {
    expect(getErrorMessage(axiosError(null))).toContain('Impossible de joindre le serveur')
  })
  it('handles plain errors and unknown values', () => {
    expect(getErrorMessage(new Error('oups'))).toBe('oups')
    expect(getErrorMessage('x')).toBe('Une erreur inattendue est survenue.')
  })
})

describe('getFieldErrors / isServiceUnavailable', () => {
  it('extracts per-field validation errors', () => {
    expect(getFieldErrors(axiosError(400, { errors: { email: 'Email invalide' } }))).toEqual({ email: 'Email invalide' })
    expect(getFieldErrors(new Error('x'))).toEqual({})
  })
  it('detects an unavailable downstream service', () => {
    expect(isServiceUnavailable(axiosError(503))).toBe(true)
    expect(isServiceUnavailable(axiosError(null))).toBe(true)
    expect(isServiceUnavailable(axiosError(404))).toBe(false)
  })
})

describe('isNotFound', () => {
  it('recognises a 404 only', () => {
    expect(isNotFound(axiosError(404))).toBe(true)
    expect(isNotFound(axiosError(500))).toBe(false)
    expect(isNotFound(new Error('x'))).toBe(false)
  })
})
