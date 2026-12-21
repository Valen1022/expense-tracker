import { useEffect, useState, type FormEvent } from 'react'
import { listCategories } from '../api/categories'
import { ApiRequestError } from '../api/client'
import { createTransaction, updateTransaction } from '../api/transactions'
import type { Category, CategoryType, Transaction } from '../api/types'
import { todayLocal } from '../format/date'
import { formatMoney } from '../format/money'
import {
  DATE_FIRST,
  DATE_LAST,
  NOTE_MAX,
  isTransactionField,
  parseAmount,
  validateTransaction,
  withFieldLabel,
  type TransactionErrors,
} from '../pages/transactionValidation'
import Modal from './Modal'

interface TransactionFormModalProps {
  /** Left out for a new transaction. Given, the form edits that transaction and saves over it. */
  transaction?: Transaction
  onClose: () => void
  onSaved: (saved: Transaction) => void
}

/** Turns the server's answer to a failed save into messages for fields, or one message for the form. */
function readFailure(failure: unknown): { errors: TransactionErrors; message: string | null } {
  if (!(failure instanceof ApiRequestError)) {
    return { errors: {}, message: 'Something went wrong. Please try again.' }
  }
  const errors: TransactionErrors = {}
  for (const { field, message } of failure.fieldErrors) {
    if (isTransactionField(field) && errors[field] === undefined) errors[field] = withFieldLabel(field, message)
  }
  return Object.keys(errors).length > 0 ? { errors, message: null } : { errors, message: failure.message }
}

/** The form for a new transaction or for editing one, in a dialog. The pages that open it decide what happens after a save. */
export default function TransactionFormModal({ transaction, onClose, onSaved }: TransactionFormModalProps) {
  const [type, setType] = useState<CategoryType>(transaction?.type ?? 'EXPENSE')
  const [amount, setAmount] = useState(transaction ? String(transaction.amount) : '')
  const [date, setDate] = useState(() => transaction?.transactionDate ?? todayLocal())
  const [categoryId, setCategoryId] = useState(transaction ? String(transaction.categoryId) : '')
  const [note, setNote] = useState(transaction?.note ?? '')
  const [errors, setErrors] = useState<TransactionErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  const [categories, setCategories] = useState<Category[] | null>(null)
  const [categoryLoadError, setCategoryLoadError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  // Archived categories come too: a transaction being edited may keep the one it already has.
  useEffect(() => {
    let cancelled = false
    listCategories({ includeArchived: true })
      .then((list) => {
        if (!cancelled) setCategories(list)
      })
      .catch((failure: unknown) => {
        if (!cancelled) {
          setCategoryLoadError(failure instanceof Error ? failure.message : 'Could not load your categories.')
        }
      })
    return () => {
      cancelled = true
    }
  }, [attempt])

  function retryCategories() {
    setCategoryLoadError(null)
    setAttempt((n) => n + 1)
  }

  function changeType(next: CategoryType) {
    setType(next)
    const chosen = categories?.find((c) => String(c.id) === categoryId)
    if (chosen && chosen.type !== next) setCategoryId('')
  }

  // A new transaction needs an active category. An edited one may also keep its own archived category.
  const options = (categories ?? []).filter(
    (c) => c.type === type && (!c.archived || c.id === transaction?.categoryId),
  )
  const amountCheck = parseAmount(amount)
  const preview = 'value' in amountCheck ? formatMoney(amountCheck.value) : null

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    const { errors: found, request } = validateTransaction({ amount, date, categoryId, note })
    setErrors(found)
    setFormError(null)
    if (request === null) return

    setSaving(true)
    try {
      onSaved(transaction ? await updateTransaction(transaction.id, request) : await createTransaction(request))
    } catch (failure) {
      const read = readFailure(failure)
      setErrors(read.errors)
      setFormError(read.message)
    } finally {
      setSaving(false)
    }
  }

  const categoriesReady = categories !== null
  const title = transaction ? 'Edit transaction' : 'Add transaction'
  return (
    <Modal title={title} onClose={onClose}>
      <form onSubmit={onSubmit} noValidate aria-label={title}>
        {formError && (
          <p role="alert" className="form-error banner-error">
            {formError}
          </p>
        )}

        <fieldset className="type-toggle">
          <legend>Type</legend>
          <label>
            <input type="radio" name="type" value="EXPENSE" checked={type === 'EXPENSE'} onChange={() => changeType('EXPENSE')} />
            <span>Expense</span>
          </label>
          <label>
            <input type="radio" name="type" value="INCOME" checked={type === 'INCOME'} onChange={() => changeType('INCOME')} />
            <span>Income</span>
          </label>
        </fieldset>

        <div className="field">
          <label htmlFor="tx-amount">Amount (IDR)</label>
          <input
            id="tx-amount"
            type="text"
            inputMode="decimal"
            autoComplete="off"
            data-autofocus
            value={amount}
            onChange={(e) => setAmount(e.target.value)}
            aria-invalid={errors.amount ? true : undefined}
            aria-describedby={errors.amount ? 'tx-amount-error' : 'tx-amount-help'}
          />
          {errors.amount ? (
            <small id="tx-amount-error" className="field-error" role="alert">
              {errors.amount}
            </small>
          ) : (
            <small id="tx-amount-help" className="hint">
              {preview ?? 'Digits only, with a dot for decimals: 15000 or 15000.50'}
            </small>
          )}
        </div>

        <div className="field">
          <label htmlFor="tx-date">Date</label>
          <input
            id="tx-date"
            type="date"
            min={DATE_FIRST}
            max={DATE_LAST}
            value={date}
            onChange={(e) => setDate(e.target.value)}
            aria-invalid={errors.transactionDate ? true : undefined}
            aria-describedby={errors.transactionDate ? 'tx-date-error' : undefined}
          />
          {errors.transactionDate && (
            <small id="tx-date-error" className="field-error" role="alert">
              {errors.transactionDate}
            </small>
          )}
        </div>

        <div className="field">
          <label htmlFor="tx-category">Category</label>
          <select
            id="tx-category"
            value={categoryId}
            disabled={!categoriesReady}
            onChange={(e) => setCategoryId(e.target.value)}
            aria-invalid={errors.categoryId ? true : undefined}
            aria-describedby={errors.categoryId ? 'tx-category-error' : undefined}
          >
            <option value="">{categoriesReady ? 'Choose a category' : 'Loading categories…'}</option>
            {options.map((c) => (
              <option key={c.id} value={c.id}>
                {c.archived ? `${c.name} (archived)` : c.name}
              </option>
            ))}
          </select>
          {errors.categoryId && (
            <small id="tx-category-error" className="field-error" role="alert">
              {errors.categoryId}
            </small>
          )}
          {categoryLoadError && (
            <small className="field-error" role="alert">
              {categoryLoadError}{' '}
              <button type="button" className="btn-small btn-secondary" onClick={retryCategories}>
                Try again
              </button>
            </small>
          )}
          {categoriesReady && options.length === 0 && (
            <small className="hint">
              You have no active {type === 'EXPENSE' ? 'expense' : 'income'} categories. Add one on the Categories page.
            </small>
          )}
        </div>

        <div className="field">
          <label htmlFor="tx-note">Note (optional)</label>
          <input
            id="tx-note"
            type="text"
            autoComplete="off"
            value={note}
            onChange={(e) => setNote(e.target.value)}
            aria-invalid={errors.note ? true : undefined}
            aria-describedby={errors.note ? 'tx-note-error' : undefined}
          />
          {errors.note ? (
            <small id="tx-note-error" className="field-error" role="alert">
              {errors.note}
            </small>
          ) : (
            note.length > NOTE_MAX - 40 && <small className="hint">{NOTE_MAX - note.length} characters left</small>
          )}
        </div>

        <div className="modal-actions">
          <button type="button" className="btn-small btn-secondary" onClick={onClose}>
            Cancel
          </button>
          <button type="submit" className="btn-small" disabled={saving || !categoriesReady}>
            {saving ? 'Saving…' : 'Save'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
