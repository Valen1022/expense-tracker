import { apiFetch } from './client'
import type { Budget } from './types'

export function listBudgets(month: string): Promise<Budget[]> {
  return apiFetch<Budget[]>(`/budgets?month=${encodeURIComponent(month)}`)
}

/** Creates the budget or replaces its amount. */
export function saveBudget(month: string, categoryId: number, amount: number): Promise<Budget> {
  return apiFetch<Budget>(`/budgets/${month}/${categoryId}`, { method: 'PUT', body: JSON.stringify({ amount }) })
}

export function deleteBudget(month: string, categoryId: number): Promise<void> {
  return apiFetch<void>(`/budgets/${month}/${categoryId}`, { method: 'DELETE' })
}
