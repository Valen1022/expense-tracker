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

export interface LoginRequest {
  email: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  tokenType: 'Bearer'
  expiresInSeconds: number
  user: User
}

export type CategoryType = 'EXPENSE' | 'INCOME'

export interface Category {
  id: number
  name: string
  type: CategoryType
  archived: boolean
}

export interface CreateCategoryRequest {
  name: string
  type: CategoryType
}

/** Rename, archive, or both. A field that is left out stays as it is. */
export interface UpdateCategoryRequest {
  name?: string
  archived?: boolean
}
