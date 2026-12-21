import { useState } from 'react'
import { ApiRequestError } from '../api/client'
import { deleteTransaction } from '../api/transactions'
import type { Transaction } from '../api/types'
import { formatDate } from '../format/date'
import { formatSigned } from '../format/money'
import Modal from './Modal'

interface DeleteTransactionDialogProps {
  transaction: Transaction
  onClose: () => void
  /** Called once the transaction is gone, whether this dialog deleted it or it was already gone. */
  onDeleted: (alreadyGone: boolean) => void
}

/** Asks before deleting. The focus starts on Cancel, so a stray Enter never deletes anything. */
export default function DeleteTransactionDialog({ transaction, onClose, onDeleted }: DeleteTransactionDialogProps) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function confirm() {
    setBusy(true)
    setError(null)
    try {
      await deleteTransaction(transaction.id)
      onDeleted(false)
    } catch (failure) {
      if (failure instanceof ApiRequestError && failure.status === 404) {
        onDeleted(true)
      } else {
        setError(failure instanceof Error ? failure.message : 'Something went wrong. Please try again.')
        setBusy(false)
      }
    }
  }

  return (
    <Modal title="Delete transaction?" onClose={onClose}>
      {error && (
        <p role="alert" className="form-error banner-error">
          {error}
        </p>
      )}
      <p className="delete-summary">
        <strong>{formatSigned(transaction.amount, transaction.type)}</strong> · {transaction.categoryName} ·{' '}
        {formatDate(transaction.transactionDate)}
        {transaction.note && <span className="hint delete-note">{transaction.note}</span>}
      </p>
      <p className="hint">This cannot be undone.</p>
      <div className="modal-actions">
        <button type="button" className="btn-small btn-secondary" data-autofocus onClick={onClose}>
          Cancel
        </button>
        <button type="button" className="btn-small btn-danger" disabled={busy} onClick={confirm}>
          {busy ? 'Deleting…' : 'Delete'}
        </button>
      </div>
    </Modal>
  )
}
