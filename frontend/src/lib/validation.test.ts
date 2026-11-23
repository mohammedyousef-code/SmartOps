import { describe, expect, it } from 'vitest'
import { hasErrors, validateEmail, validatePassword, validateRequired } from './validation'

describe('validateEmail', () => {
  it('rejects empty and malformed addresses', () => {
    expect(validateEmail('')).toBe("L'email est obligatoire")
    expect(validateEmail('pas-un-email')).toBe('Email invalide')
    expect(validateEmail('a@b')).toBe('Email invalide')
  })
  it('accepts a valid address', () => {
    expect(validateEmail(' sara@smartops.local ')).toBeNull()
  })
})

describe('validatePassword (mêmes règles que le backend)', () => {
  it('requires 10 characters, a letter and a digit', () => {
    expect(validatePassword('')).toBe('Le mot de passe est obligatoire')
    expect(validatePassword('court1')).toBe('Au moins 10 caractères')
    expect(validatePassword('uniquementlettres')).toBe('Doit contenir une lettre et un chiffre')
    expect(validatePassword('1234567890123')).toBe('Doit contenir une lettre et un chiffre')
    expect(validatePassword('MotDePasse123')).toBeNull()
  })
})

describe('validateRequired / hasErrors', () => {
  it('checks presence and maximum length', () => {
    expect(validateRequired('  ', 'Le titre')).toBe('Le titre est obligatoire')
    expect(validateRequired('x'.repeat(11), 'Le titre', 10)).toBe('Le titre : 10 caractères maximum')
    expect(validateRequired('ok', 'Le titre')).toBeNull()
  })
  it('detects any error in a form', () => {
    expect(hasErrors({ a: null, b: undefined })).toBe(false)
    expect(hasErrors({ a: null, b: 'erreur' })).toBe(true)
  })
})
