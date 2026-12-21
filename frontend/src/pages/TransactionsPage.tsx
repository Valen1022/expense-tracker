import { useEffect, useRef, useState } from 'react'
import { Navigate, useSearchParams } from 'react-router-dom'
import { listTransactions } from '../api/transactions'
import type { Transaction, TransactionPage } from '../api/types'
import DeleteTransactionDialog from '../components/DeleteTransactionDialog'
import TransactionFormModal from '../components/TransactionFormModal'
import { formatDate } from '../format/date'
import { formatSigned } from '../format/money'

/** A page number from the address bar. Anything that is not a whole number from 1 up means page 1. */
function parsePage(text: string | null): number {
  const value = Number(text)
  return Number.isInteger(value) && value >= 1 ? value : 1
}

/** A message above the list. The counter makes two equal messages in a row count as two. */
interface Notice {
  text: string
  n: number
}

/** What the last request produced, tagged with the request it answered so a late answer is never mistaken for a current one. */
interface Outcome {
  key: string
  data?: TransactionPage
  error?: string
}

export default function TransactionsPage() {
  const [params, setParams] = useSearchParams()
  const page = parsePage(params.get('page'))
  const [reloads, setReloads] = useState(0)
  const [outcome, setOutcome] = useState<Outcome | null>(null)
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState<Transaction | null>(null)
  const [deleting, setDeleting] = useState<Transaction | null>(null)
  const [notice, setNotice] = useState<Notice | null>(null)
  const headingRef = useRef<HTMLHeadingElement>(null)

  const key = `${page}:${reloads}`
  useEffect(() => {
    let cancelled = false
    listTransactions({ page })
      .then((data) => {
        if (!cancelled) setOutcome({ key, data })
      })
      .catch((failure: unknown) => {
        if (!cancelled) {
          setOutcome({ key, error: failure instanceof Error ? failure.message : 'Could not load your transactions.' })
        }
      })
    return () => {
      cancelled = true
    }
  }, [page, key])

  const loading = outcome === null || outcome.key !== key
  const data = outcome?.data
  const loadError = !loading ? outcome.error : undefined

  function goToPage(next: number) {
    setNotice(null)
    setParams(next <= 1 ? {} : { page: String(next) })
  }

  function announce(text: string) {
    setNotice((current) => ({ text, n: (current?.n ?? 0) + 1 }))
  }

  function saved() {
    setAdding(false)
    announce('Transaction saved.')
    setReloads((n) => n + 1)
  }

  function edited() {
    setEditing(null)
    announce('Transaction updated.')
    setReloads((n) => n + 1)
  }

  function deleted(alreadyGone: boolean) {
    setDeleting(null)
    announce(alreadyGone ? 'That transaction was already deleted.' : 'Transaction deleted.')
    setReloads((n) => n + 1)
  }

  // A deleted row takes its Delete button with it, so focus goes to the heading instead of being lost.
  const deletionNotice = notice?.text.includes('deleted') ? notice.n : null
  useEffect(() => {
    if (deletionNotice !== null) headingRef.current?.focus()
  }, [deletionNotice])

  // After deletes the saved page number can be past the end; step back to the last page that exists.
  if (!loading && data && data.content.length === 0 && data.totalElements > 0) {
    return <Navigate to={data.totalPages <= 1 ? '/transactions' : `/transactions?page=${data.totalPages}`} replace />
  }

  return (
    <>
      <div className="page-header">
        <h1 ref={headingRef} tabIndex={-1}>
          Transactions
        </h1>
        <button type="button" className="btn-small" onClick={() => setAdding(true)}>
          Add transaction
        </button>
      </div>

      {notice && (
        <p role="status" className="notice">
          {notice.text}
        </p>
      )}

      {loadError !== undefined && (
        <>
          <p role="alert" className="form-error banner-error">
            {loadError}
          </p>
          <button type="button" className="btn-small btn-secondary" onClick={() => setReloads((n) => n + 1)}>
            Try again
          </button>
        </>
      )}

      {data === undefined && loadError === undefined && (
        <p role="status" className="page-status">
          Loading…
        </p>
      )}

      {data !== undefined && loadError === undefined && (
        <div aria-busy={loading}>
          {data.totalElements === 0 ? (
            <div className="card empty-state">
              <p>No transactions yet.</p>
              <button type="button" className="btn-small" onClick={() => setAdding(true)}>
                Add your first transaction
              </button>
            </div>
          ) : (
            <>
              <TransactionTable rows={data.content} onEdit={setEditing} onDelete={setDeleting} />
              <Pager data={data} onPage={goToPage} />
            </>
          )}
        </div>
      )}

      {adding && <TransactionFormModal onClose={() => setAdding(false)} onSaved={saved} />}
      {editing && <TransactionFormModal transaction={editing} onClose={() => setEditing(null)} onSaved={edited} />}
      {deleting && (
        <DeleteTransactionDialog transaction={deleting} onClose={() => setDeleting(null)} onDeleted={deleted} />
      )}
    </>
  )
}

interface TransactionTableProps {
  rows: Transaction[]
  onEdit: (transaction: Transaction) => void
  onDelete: (transaction: Transaction) => void
}

function TransactionTable({ rows, onEdit, onDelete }: TransactionTableProps) {
  return (
    <div className="card table-card">
      <table className="tx-table">
        <caption className="sr-only">Your transactions, newest first</caption>
        <thead>
          <tr>
            <th scope="col">Date</th>
            <th scope="col">Category</th>
            <th scope="col">Note</th>
            <th scope="col" className="amount-col">
              Amount
            </th>
            <th scope="col" className="actions-col">
              <span className="sr-only">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {rows.map((t) => {
            // Rows can look alike, so each button names its own row.
            const label = `${t.categoryName}, ${formatDate(t.transactionDate)}, ${formatSigned(t.amount, t.type)}`
            return (
              <tr key={t.id}>
                <td className="tx-date">
                  <time dateTime={t.transactionDate}>{formatDate(t.transactionDate)}</time>
                </td>
                <td className="tx-category">{t.categoryName}</td>
                <td className="tx-note">{t.note}</td>
                <td className={`tx-amount ${t.type === 'INCOME' ? 'is-income' : 'is-expense'}`}>
                  {formatSigned(t.amount, t.type)}
                </td>
                <td className="tx-actions">
                  <button
                    type="button"
                    className="btn-small btn-secondary"
                    aria-label={`Edit ${label}`}
                    onClick={() => onEdit(t)}
                  >
                    Edit
                  </button>
                  <button
                    type="button"
                    className="btn-small btn-secondary"
                    aria-label={`Delete ${label}`}
                    onClick={() => onDelete(t)}
                  >
                    Delete
                  </button>
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}

function Pager({ data, onPage }: { data: TransactionPage; onPage: (page: number) => void }) {
  const { page, totalPages, totalElements } = data
  return (
    <nav aria-label="Pages" className="pager">
      <span className="hint">
        {totalElements} {totalElements === 1 ? 'transaction' : 'transactions'}
      </span>
      <span className="pager-controls">
        <button type="button" className="btn-small btn-secondary" disabled={page <= 1} onClick={() => onPage(page - 1)}>
          Previous
        </button>
        <span aria-live="polite">
          Page {page} of {totalPages}
        </span>
        <button
          type="button"
          className="btn-small btn-secondary"
          disabled={page >= totalPages}
          onClick={() => onPage(page + 1)}
        >
          Next
        </button>
      </span>
    </nav>
  )
}
