import { apiBlob, apiFetch } from './client'
import type { CategoryType, Transaction, TransactionPage, TransactionRequest } from './types'

export interface TransactionQuery {
  /** Both ends count. An empty or missing date means no limit on that side. */
  from?: string
  to?: string
  categoryId?: string
  type?: CategoryType
  /** Words to find in the note, ignoring case. */
  q?: string
  page?: number
  size?: number
}

/** Newest first. The server counts pages from 1 and caps the size at 100. Empty filters are not sent. */
export function listTransactions(query: TransactionQuery = {}): Promise<TransactionPage> {
  const params = new URLSearchParams()
  if (query.from) params.set('from', query.from)
  if (query.to) params.set('to', query.to)
  if (query.categoryId) params.set('categoryId', query.categoryId)
  if (query.type) params.set('type', query.type)
  if (query.q) params.set('q', query.q)
  if (query.page !== undefined) params.set('page', String(query.page))
  if (query.size !== undefined) params.set('size', String(query.size))
  const text = params.toString()
  return apiFetch<TransactionPage>(`/transactions${text ? `?${text}` : ''}`)
}

export function createTransaction(request: TransactionRequest): Promise<Transaction> {
  return apiFetch<Transaction>('/transactions', { method: 'POST', body: JSON.stringify(request) })
}

/** A PUT replaces the whole transaction, so every field is sent. */
export function updateTransaction(id: number, request: TransactionRequest): Promise<Transaction> {
  return apiFetch<Transaction>(`/transactions/${id}`, { method: 'PUT', body: JSON.stringify(request) })
}

export async function deleteTransaction(id: number): Promise<void> {
  await apiFetch<void>(`/transactions/${id}`, { method: 'DELETE' })
}

/** One month (yyyy-MM) as a CSV file. */
export function exportTransactions(month: string): Promise<Blob> {
  return apiBlob(`/transactions/export?month=${encodeURIComponent(month)}`)
}
