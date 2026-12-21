import { vi } from 'vitest'

function base64Url(value: object): string {
  return btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_')
}

/** A token shaped like the server's: the app reads only the exp claim, so the signature is a dummy. */
export function fakeJwt(expiresInSeconds: number, subject = '7'): string {
  const exp = Math.floor(Date.now() / 1000) + expiresInSeconds
  return `${base64Url({ alg: 'HS256' })}.${base64Url({ sub: subject, exp })}.signature`
}

export function jsonResponse(status: number, body?: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

export function errorBody(status: number, message: string, path = '/api/v1/x', fieldErrors: unknown[] = []) {
  return {
    timestamp: '2026-12-21T08:00:00.000Z',
    status,
    error: status === 401 ? 'Unauthorized' : 'Error',
    message,
    path,
    fieldErrors,
  }
}

type Route = (request: { url: string; init: RequestInit; headers: Headers; json: unknown }) => Response | Promise<Response>

/**
 * Replaces fetch with a table of routes keyed "METHOD /path" (without /api/v1, with any query string).
 * A key that ends in * covers every address that starts with the text before it. An exact key wins over a
 * starred one. A request that no route covers fails the test instead of silently returning nothing.
 */
export function stubApi(routes: Record<string, Route>) {
  const fn = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = String(input).replace(/^.*\/api\/v1/, '')
    const key = `${init.method ?? 'GET'} ${url}`
    const route =
      routes[key] ??
      Object.entries(routes).find(([pattern]) => pattern.endsWith('*') && key.startsWith(pattern.slice(0, -1)))?.[1]
    if (!route) throw new Error(`Unexpected request: ${key}`)
    const headers = new Headers(init.headers)
    const json: unknown = typeof init.body === 'string' ? JSON.parse(init.body) : undefined
    return route({ url, init, headers, json })
  })
  vi.stubGlobal('fetch', fn)
  return fn
}
