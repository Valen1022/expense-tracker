import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { fetchMe, login as loginRequest } from '../api/auth'
import { configureAuth } from '../api/client'
import type { User } from '../api/types'
import { AuthContext, type AuthState, type AuthStatus } from './auth-context'
import { clearToken, isExpired, readToken, saveToken } from './tokenStorage'

/** A stored token that is already past its expiry is dropped before any request is sent. */
function loadStoredToken(): { token: string | null; expired: boolean } {
  const stored = readToken()
  if (stored === null) return { token: null, expired: false }
  if (isExpired(stored)) {
    clearToken()
    return { token: null, expired: true }
  }
  return { token: stored, expired: false }
}

export default function AuthProvider({ children }: { children: ReactNode }) {
  const [initial] = useState(loadStoredToken)
  const tokenRef = useRef<string | null>(initial.token)
  const [status, setStatus] = useState<AuthStatus>(initial.token ? 'loading' : 'anonymous')
  const [user, setUser] = useState<User | null>(null)
  const [sessionExpired, setSessionExpired] = useState(initial.expired)

  const endSession = useCallback((expired: boolean) => {
    tokenRef.current = null
    clearToken()
    setUser(null)
    setStatus('anonymous')
    setSessionExpired(expired)
  }, [])

  // The API client reads the token from here and reports a 401 back, so no page deals with either.
  useEffect(() => {
    configureAuth({ getToken: () => tokenRef.current, onUnauthorized: () => endSession(true) })
    return () => configureAuth(null)
  }, [endSession])

  // After a reload the token is still there but the user is not: ask the server who it belongs to.
  useEffect(() => {
    if (tokenRef.current === null) return
    let cancelled = false
    fetchMe()
      .then((me) => {
        if (cancelled) return
        setUser(me)
        setStatus('authenticated')
      })
      .catch(() => {
        // A 401 already ended the session. Any other failure (network, server) leaves the login page.
        if (!cancelled) setStatus((current) => (current === 'loading' ? 'anonymous' : current))
      })
    return () => {
      cancelled = true
    }
  }, [])

  const login = useCallback(async (email: string, password: string) => {
    const response = await loginRequest({ email, password })
    tokenRef.current = response.accessToken
    saveToken(response.accessToken)
    setUser(response.user)
    setSessionExpired(false)
    setStatus('authenticated')
  }, [])

  const logout = useCallback(() => endSession(false), [endSession])

  const value = useMemo<AuthState>(
    () => ({ status, user, sessionExpired, login, logout }),
    [status, user, sessionExpired, login, logout],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
