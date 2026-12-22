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
  /** Only on the answer to a save that brings a budget to 80% or more. */
  budgetNotice?: BudgetNotice
}

export interface BudgetNotice {
  categoryId: number
  categoryName: string
  month: string
  percentUsed: number
  status: 'WARNING' | 'OVER'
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
  /** The plain sum of the rows in the result, income and expense alike. The page shows it only when a type or category is chosen. */
  totalAmount: number
}

export interface CategoryShare {
  categoryId: number
  name: string
  amount: number
  /** Two decimals; the shares of one month add up to exactly 100. */
  percent: number
}

export interface DayExpense {
  /** A calendar day as YYYY-MM-DD. */
  date: string
  expense: number
}

/** One month of money. The expenses are shared out by category, largest first, and every day of the month is listed. */
export interface MonthlySummary {
  totalIncome: number
  totalExpense: number
  balance: number
  /** Total expense of the month before; 0 when there was none. */
  previousMonthExpense: number
  /** Negative when less was spent; null when the month before had no expense. */
  expenseChangePercent: number | null
  byCategory: CategoryShare[]
  daily: DayExpense[]
}

export type BudgetStatus = 'OK' | 'WARNING' | 'OVER'

/** One category's limit for one month. remaining is negative once the budget is exceeded. */
export interface Budget {
  categoryId: number
  categoryName: string
  month: string
  amount: number
  spent: number
  remaining: number
  percentUsed: number
  status: BudgetStatus
}
