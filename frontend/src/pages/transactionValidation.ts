import type { TransactionRequest } from '../api/types'

export type TransactionField = 'categoryId' | 'amount' | 'transactionDate' | 'note'
export type TransactionErrors = Partial<Record<TransactionField, string>>

export interface TransactionValues {
  amount: string
  date: string
  categoryId: string
  note: string
}

/** The same limits as the server, so most mistakes are caught before a request is sent. */
export const AMOUNT_MAX = 999_999_999_999.99
export const NOTE_MAX = 255
export const DATE_FIRST = '2000-01-01'
export const DATE_LAST = '2099-12-31'

const FIELD_LABELS: Record<TransactionField, string> = {
  categoryId: 'Category',
  amount: 'Amount',
  transactionDate: 'Date',
  note: 'Note',
}

export function isTransactionField(name: string): name is TransactionField {
  return name in FIELD_LABELS
}

/** "Amount must be greater than 0": the server's message for a field, with the field's name in front. */
export function withFieldLabel(field: TransactionField, message: string): string {
  return `${FIELD_LABELS[field]} ${message}`
}

/**
 * Reads the amount the way people type it here: digits, and a dot for decimals. A dot that stands for
 * thousands ("15.000") has three decimals and is refused, so a typo can never become 15 rupiah.
 */
export function parseAmount(text: string): { value: number } | { error: string } {
  const trimmed = text.trim()
  if (trimmed === '') return { error: 'Enter an amount' }
  if (!/^\d+(\.\d+)?$/.test(trimmed)) {
    return { error: 'Use digits and a dot for decimals, for example 15000 or 15000.50' }
  }
  const decimals = trimmed.split('.')[1]
  if (decimals !== undefined && decimals.length > 2) return { error: 'Use at most 2 decimal places' }
  const value = Number(trimmed)
  if (value <= 0) return { error: 'Enter an amount greater than 0' }
  if (value > AMOUNT_MAX) return { error: `Use at most ${AMOUNT_MAX.toFixed(2)}` }
  return { value }
}

export function validateTransaction(values: TransactionValues): {
  errors: TransactionErrors
  request: TransactionRequest | null
} {
  const errors: TransactionErrors = {}

  const amount = parseAmount(values.amount)
  if ('error' in amount) errors.amount = amount.error

  if (!/^\d{4}-\d{2}-\d{2}$/.test(values.date)) {
    errors.transactionDate = 'Choose a date'
  } else if (values.date < DATE_FIRST || values.date > DATE_LAST) {
    errors.transactionDate = 'Use a date from 2000 to 2099'
  }

  const categoryId = Number(values.categoryId)
  if (values.categoryId === '' || !Number.isInteger(categoryId)) errors.categoryId = 'Choose a category'

  const note = values.note.trim()
  if (note.length > NOTE_MAX) errors.note = `Use at most ${NOTE_MAX} characters`

  if (Object.keys(errors).length > 0 || 'error' in amount) return { errors, request: null }
  return {
    errors,
    request: {
      categoryId,
      amount: amount.value,
      transactionDate: values.date,
      note: note === '' ? null : note,
    },
  }
}
