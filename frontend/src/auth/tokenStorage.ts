const KEY = 'expense-tracker.token'

/**
 * The token lives in localStorage so a reload keeps the user signed in. Storage can throw (private
 * mode, blocked cookies), so every call is guarded: the session then lasts only until the page closes.
 */
export function readToken(): string | null {
  try {
    return localStorage.getItem(KEY)
  } catch {
    return null
  }
}

export function saveToken(token: string): void {
  try {
    localStorage.setItem(KEY, token)
  } catch {
    // Keep going: the token is still held in memory.
  }
}

export function clearToken(): void {
  try {
    localStorage.removeItem(KEY)
  } catch {
    // Nothing to clear.
  }
}

/** Reads the exp claim (seconds since 1970) from a JWT without checking its signature. */
function expiryOf(token: string): number | null {
  const payload = token.split('.')[1]
  if (!payload) return null
  try {
    const base64 = payload.replace(/-/g, '+').replace(/_/g, '/')
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4)
    const claims: unknown = JSON.parse(atob(padded))
    if (typeof claims === 'object' && claims !== null && 'exp' in claims && typeof claims.exp === 'number') {
      return claims.exp
    }
    return null
  } catch {
    return null
  }
}

/**
 * True when the token is past its expiry, or cannot be read at all. This is only a courtesy check
 * so the app can skip a doomed request; the server still decides.
 */
export function isExpired(token: string, nowMs: number = Date.now()): boolean {
  const exp = expiryOf(token)
  return exp === null || exp * 1000 <= nowMs
}
