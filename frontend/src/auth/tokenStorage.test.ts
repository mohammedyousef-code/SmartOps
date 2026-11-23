import { describe, expect, it } from 'vitest'
import { tokenStorage } from './tokenStorage'

describe('tokenStorage', () => {
  it('stores the refresh token in sessionStorage only', () => {
    tokenStorage.setRefreshToken('abc')
    expect(tokenStorage.getRefreshToken()).toBe('abc')
    expect(sessionStorage.getItem('smartops.refreshToken')).toBe('abc')
    expect(localStorage.length).toBe(0)
  })
  it('clears the token', () => {
    tokenStorage.setRefreshToken('abc')
    tokenStorage.clear()
    expect(tokenStorage.getRefreshToken()).toBeNull()
  })
})
