import type { Category, CategoryType, Transaction, TransactionPage, TransactionRequest } from '../api/types'
import { errorBody, jsonResponse, stubApi } from './helpers'

export const CATEGORIES: Category[] = [
  { id: 1, name: 'Food and drink', type: 'EXPENSE', archived: false },
  { id: 2, name: 'Transport', type: 'EXPENSE', archived: false },
  { id: 3, name: 'Old hobby', type: 'EXPENSE', archived: true },
  { id: 4, name: 'Salary', type: 'INCOME', archived: false },
]

export function makeTransaction(id: number, overrides: Partial<Transaction> = {}): Transaction {
  const category = overrides.categoryId ? CATEGORIES.find((c) => c.id === overrides.categoryId)! : CATEGORIES[0]
  return {
    id,
    categoryId: category.id,
    categoryName: category.name,
    type: category.type as CategoryType,
    amount: 10000,
    transactionDate: '2026-12-01',
    note: null,
    createdAt: '2026-12-01T03:00:00Z',
    ...overrides,
  }
}

const PAGE_SIZE = 20
/** Pages the fake answers for. The test stub needs every address spelled out, so a few more than any test uses. */
const PAGES_SERVED = 12
const IDS_SERVED = 120

type Routes = Parameters<typeof stubApi>[0]

/**
 * An in-memory stand-in for the categories and transactions endpoints, with the same paging
 * and ordering rules as the real server: pages count from 1, newest date first, then newest id.
 */
export function fakeLedger(initial: Transaction[] = [], categories: Category[] = CATEGORIES, extra: Routes = {}) {
  const rows = initial.map((t) => ({ ...t }))
  let nextId = Math.max(0, ...rows.map((t) => t.id)) + 1

  const page = (number: number): TransactionPage => {
    const sorted = [...rows].sort((a, b) => b.transactionDate.localeCompare(a.transactionDate) || b.id - a.id)
    const start = (number - 1) * PAGE_SIZE
    return {
      content: sorted.slice(start, start + PAGE_SIZE),
      page: number,
      size: PAGE_SIZE,
      totalElements: rows.length,
      totalPages: Math.ceil(rows.length / PAGE_SIZE),
      totalAmount: rows.reduce((sum, t) => sum + t.amount, 0),
    }
  }

  const routes: Routes = {
    'GET /categories?includeArchived=true': () => jsonResponse(200, categories),
    'POST /transactions': ({ json }) => {
      const body = json as TransactionRequest
      const category = categories.find((c) => c.id === body.categoryId)
      if (!category) return jsonResponse(404, errorBody(404, 'Category not found'))
      if (category.archived) {
        return jsonResponse(
          400,
          errorBody(400, 'Validation failed', '/api/v1/transactions', [
            { field: 'categoryId', message: 'is archived; choose an active category' },
          ]),
        )
      }
      const created = makeTransaction(nextId++, {
        categoryId: category.id,
        amount: body.amount,
        transactionDate: body.transactionDate,
        note: body.note,
      })
      rows.push(created)
      return jsonResponse(201, created)
    },
  }
  // PUT and DELETE for every ID a test is likely to use; the stub needs each address spelled out.
  for (let id = 1; id <= IDS_SERVED; id++) {
    routes[`PUT /transactions/${id}`] = ({ json }) => {
      const body = json as TransactionRequest
      const row = rows.find((t) => t.id === id)
      if (!row) return jsonResponse(404, errorBody(404, 'Transaction not found'))
      const category = categories.find((c) => c.id === body.categoryId)
      if (!category) return jsonResponse(404, errorBody(404, 'Category not found'))
      if (category.archived && category.id !== row.categoryId) {
        return jsonResponse(
          400,
          errorBody(400, 'Validation failed', `/api/v1/transactions/${id}`, [
            { field: 'categoryId', message: 'is archived; choose an active category' },
          ]),
        )
      }
      Object.assign(
        row,
        makeTransaction(id, {
          categoryId: category.id,
          amount: body.amount,
          transactionDate: body.transactionDate,
          note: body.note,
          createdAt: row.createdAt,
        }),
      )
      return jsonResponse(200, row)
    }
    routes[`DELETE /transactions/${id}`] = () => {
      const at = rows.findIndex((t) => t.id === id)
      if (at < 0) return jsonResponse(404, errorBody(404, 'Transaction not found'))
      rows.splice(at, 1)
      return new Response(null, { status: 204 })
    }
  }
  for (let n = 1; n <= PAGES_SERVED; n++) {
    routes[`GET /transactions?page=${n}`] = () => jsonResponse(200, page(n))
  }
  // Routes a test passes in win over the ones above.
  return { api: stubApi({ ...routes, ...extra }), rows }
}

/** The bodies of the requests that used a method, in order. */
export function sentBodies(api: ReturnType<typeof stubApi>, method: string, path: string): unknown[] {
  return api.mock.calls
    .filter(([url, init]) => String(url).endsWith(`/api/v1${path}`) && (init as RequestInit | undefined)?.method === method)
    .map(([, init]) => JSON.parse((init as RequestInit).body as string))
}
