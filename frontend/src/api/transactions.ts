import { apiFetch } from './client'
import type { Transaction, TransactionPage, TransactionRequest } from './types'

export interface TransactionQuery {
  page?: number
  size?: number
}

/** Newest first. The server counts pages from 1 and caps the size at 100. */
export function listTransactions(query: TransactionQuery = {}): Promise<TransactionPage> {
  const params = new URLSearchParams()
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
