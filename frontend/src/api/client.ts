import type { ApiErrorBody, FieldError } from './types'

/** Empty by default: the browser calls the same origin and a proxy (Vite or nginx) forwards /api. */
const BASE_URL: string = import.meta.env.VITE_API_BASE_URL ?? ''

export class ApiRequestError extends Error {
  readonly status: number
  readonly fieldErrors: FieldError[]

  constructor(status: number, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiRequestError'
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

/** How the API client learns about the session. AuthProvider installs these; tests may replace them. */
export interface AuthHooks {
  getToken: () => string | null
  onUnauthorized: () => void
}

let authHooks: AuthHooks | null = null

export function configureAuth(hooks: AuthHooks | null): void {
  authHooks = hooks
}

/** Register and login must never carry a token, and a wrong password there is not an expired session. */
const OPEN_PATHS = ['/auth/register', '/auth/login']

function isApiErrorBody(value: unknown): value is ApiErrorBody {
  return typeof value === 'object' && value !== null && 'status' in value && 'message' in value
}

/** Sends a request to /api/v1 with the token. Any non-2xx answer becomes an ApiRequestError. */
async function send(path: string, init: RequestInit): Promise<Response> {
  const headers = new Headers(init.headers)
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  const token = OPEN_PATHS.includes(path) ? null : (authHooks?.getToken() ?? null)
  if (token !== null && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`)
  }

  let response: Response
  try {
    response = await fetch(`${BASE_URL}/api/v1${path}`, { ...init, headers })
  } catch {
    throw new ApiRequestError(0, 'Cannot reach the server. Check your connection and try again.')
  }

  if (!response.ok) {
    // A 401 on a call that carried a token means the session is over.
    if (response.status === 401 && token !== null) authHooks?.onUnauthorized()
    const body = safeParse(await response.text())
    if (isApiErrorBody(body)) {
      throw new ApiRequestError(response.status, body.message, body.fieldErrors ?? [])
    }
    throw new ApiRequestError(response.status, 'Something went wrong. Please try again.')
  }
  return response
}

/** Calls /api/v1 and returns the parsed JSON. */
export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const text = await (await send(path, init)).text()
  return (text ? safeParse(text) : undefined) as T
}

/** A download: the bytes as the server sent them. */
export async function apiBlob(path: string): Promise<Blob> {
  return (await send(path, {})).blob()
}

function safeParse(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}
