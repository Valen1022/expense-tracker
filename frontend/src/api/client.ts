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

function isApiErrorBody(value: unknown): value is ApiErrorBody {
  return typeof value === 'object' && value !== null && 'status' in value && 'message' in value
}

/** Calls /api/v1 and returns the parsed JSON. Any non-2xx answer becomes an ApiRequestError. */
export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (init.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  let response: Response
  try {
    response = await fetch(`${BASE_URL}/api/v1${path}`, { ...init, headers })
  } catch {
    throw new ApiRequestError(0, 'Cannot reach the server. Check your connection and try again.')
  }

  const text = await response.text()
  const body: unknown = text ? safeParse(text) : undefined

  if (!response.ok) {
    if (isApiErrorBody(body)) {
      throw new ApiRequestError(response.status, body.message, body.fieldErrors ?? [])
    }
    throw new ApiRequestError(response.status, 'Something went wrong. Please try again.')
  }
  return body as T
}

function safeParse(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}
