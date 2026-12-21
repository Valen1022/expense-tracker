import { describe, expect, it } from 'vitest'
import { fakeJwt } from '../test/helpers'
import { clearToken, isExpired, readToken, saveToken } from './tokenStorage'

describe('isExpired', () => {
  it('accepts a token that expires in the future', () => {
    expect(isExpired(fakeJwt(3600))).toBe(false)
  })

  it('rejects a token that expired a minute ago', () => {
    expect(isExpired(fakeJwt(-60))).toBe(true)
  })

  it('treats a token that cannot be read as expired', () => {
    expect(isExpired('not-a-jwt')).toBe(true)
    expect(isExpired('a.b.c')).toBe(true)
    expect(isExpired('')).toBe(true)
  })

  it('treats a token without an exp claim as expired', () => {
    const noExp = `${btoa('{"alg":"HS256"}')}.${btoa('{"sub":"7"}')}.sig`
    expect(isExpired(noExp)).toBe(true)
  })

  it('compares against the clock that is passed in', () => {
    const token = fakeJwt(3600)
    expect(isExpired(token, Date.now() + 2 * 3600 * 1000)).toBe(true)
  })
})

describe('token storage', () => {
  it('saves, reads and clears', () => {
    expect(readToken()).toBeNull()
    saveToken('abc')
    expect(readToken()).toBe('abc')
    clearToken()
    expect(readToken()).toBeNull()
  })
})
