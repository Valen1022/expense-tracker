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

/** One row of the transaction list. The type comes from the category; amount is a positive number. */
export interface Transaction {
  id: number
  categoryId: number
  categoryName: string
  type: CategoryType
  amount: number
  /** A calendar day as YYYY-MM-DD, with no time zone. */
  transactionDate: string
  note: string | null
  createdAt: string
}

export interface TransactionRequest {
  categoryId: number
  amount: number
  transactionDate: string
  note: string | null
}

/** One page of the list. The page number starts at 1, as in the URL. */
export interface TransactionPage {
  content: Transaction[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  /** The plain sum of the rows in the result, income and expense alike. Not shown until US-05 can filter by type. */
  totalAmount: number
}
