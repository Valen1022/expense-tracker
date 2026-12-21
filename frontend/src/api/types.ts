/** Shapes of the REST API (see docs/api in the dossier). Money fields arrive as JSON numbers. */

export interface FieldError {
  field: string
  message: string
}

export interface ApiErrorBody {
  timestamp: string
  status: number
  error: string
  message: string
  path: string
  fieldErrors: FieldError[]
}

export interface User {
  id: number
  email: string
  displayName: string
}

export interface RegisterRequest {
  email: string
  displayName: string
  password: string
}
