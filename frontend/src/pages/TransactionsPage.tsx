import { useEffect, useRef, useState } from 'react'
import { Navigate, useLocation, useNavigationType, useSearchParams } from 'react-router-dom'
import { listCategories } from '../api/categories'
import { listTransactions } from '../api/transactions'
import type { Category, Transaction, TransactionPage } from '../api/types'
import { categoryIcon } from '../components/categoryIcon'
import DeleteTransactionDialog from '../components/DeleteTransactionDialog'
import ExportButton from '../components/ExportButton'
import Icon from '../components/Icon'
import TransactionFilterBar from '../components/TransactionFilterBar'
import TransactionFormModal from '../components/TransactionFormModal'
import { budgetNoticeText, noticeClass } from '../format/budgetNotice'
import { formatDate, formatMonthYear, todayLocal } from '../format/date'
import { formatMoney, formatSigned } from '../format/money'
import {
  NO_FILTERS,
  narrowsList,
  rangeKind,
  readFilters,
  writeFilters,
  type Filters,
} from './transactionFilters'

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
  /** The filters the request was made with, so the label and empty message always match the rows on screen. */
  filters: Filters
  data?: TransactionPage
  error?: string
}

/** Marks an address change that the filter bar made itself, so the bar keeps what the user is typing. */
interface BarState {
  fromBar?: boolean
}

export default function TransactionsPage() {
  const [params, setParams] = useSearchParams()
  const location = useLocation()
  const navigationType = useNavigationType()
  const today = todayLocal()
  const page = parsePage(params.get('page'))
  const fromAddress = readFilters(params, today)

  const [categories, setCategories] = useState<Category[] | null>(null)
  const [categoriesFailed, setCategoriesFailed] = useState(false)
  const [reloads, setReloads] = useState(0)
  const [outcome, setOutcome] = useState<Outcome | null>(null)
  const [adding, setAdding] = useState(false)
  const [editing, setEditing] = useState<Transaction | null>(null)
  const [deleting, setDeleting] = useState<Transaction | null>(null)
  const [notice, setNotice] = useState<Notice | null>(null)
  const headingRef = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    let cancelled = false
    listCategories({ includeArchived: true })
      .then((list) => {
        if (!cancelled) setCategories(list)
      })
      .catch(() => {
        if (!cancelled) setCategoriesFailed(true)
      })
    return () => {
      cancelled = true
    }
  }, [])

  // A category in the address that is none of the user's (an old bookmark, a typed one) is ignored, not applied unseen.
  const categoryIsKnown =
    categories === null || fromAddress.categoryId === '' || categories.some((c) => String(c.id) === fromAddress.categoryId)
  const filters: Filters = categoryIsKnown ? fromAddress : { ...fromAddress, categoryId: '' }
  const { from, to, type, categoryId, q } = filters

  // The bar owns the text in its fields. It is rebuilt from the address whenever the address changes for any
  // reason other than the bar itself: the Transactions link, Clear, the back button, a link from the dashboard.
  const madeByBar = (location.state as BarState | null)?.fromBar === true && navigationType === 'REPLACE'
  const [barKey, setBarKey] = useState(location.key)
  if (!madeByBar && barKey !== location.key) setBarKey(location.key)

  const key = `${from}|${to}|${type}|${categoryId}|${q}|${page}:${reloads}`
  useEffect(() => {
    let cancelled = false
    const asked: Filters = { from, to, type, categoryId, q }
    listTransactions({ from, to, type: type || undefined, categoryId, q, page })
      .then((data) => {
        if (!cancelled) setOutcome({ key, filters: asked, data })
      })
      .catch((failure: unknown) => {
        if (!cancelled) {
          setOutcome({
            key,
            filters: asked,
            error: failure instanceof Error ? failure.message : 'Could not load your transactions.',
          })
        }
      })
    return () => {
      cancelled = true
    }
  }, [from, to, type, categoryId, q, page, key])

  const loading = outcome === null || outcome.key !== key
  const data = outcome?.data
  // While a new answer is on its way the old rows stay, so what describes them is the filters they were asked with.
  const shown = outcome?.filters ?? filters
  const loadError = !loading ? outcome.error : undefined

  function goToPage(next: number) {
    setNotice(null)
    setParams(writeFilters(filters, next, today))
  }

  function applyFilters(patch: Partial<Filters>) {
    setNotice(null)
    setParams((previous) => writeFilters({ ...readFilters(previous, today), ...patch }, 1, today), {
      replace: true,
      state: { fromBar: true } satisfies BarState,
    })
  }

  function clearFilters() {
    setNotice(null)
    setParams(writeFilters(NO_FILTERS, 1, today), { replace: true })
  }

  function announce(text: string) {
    setNotice((current) => ({ text, n: (current?.n ?? 0) + 1 }))
  }

  function withBudget(text: string, result: Transaction) {
    return result.budgetNotice ? `${text} ${budgetNoticeText(result.budgetNotice)}` : text
  }

  function saved(result: Transaction) {
    setAdding(false)
    announce(withBudget('Transaction saved.', result))
    setReloads((n) => n + 1)
  }

  function edited(result: Transaction) {
    setEditing(null)
    announce(withBudget('Transaction updated.', result))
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

  // After deletes or a narrower filter the page number can be past the end; step back to the last page that exists.
  if (!loading && data && data.content.length === 0 && data.totalElements > 0) {
    const query = writeFilters(filters, data.totalPages, today).toString()
    return <Navigate to={query === '' ? '/transactions' : `/transactions?${query}`} replace />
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

      <TransactionFilterBar
        key={barKey}
        filters={filters}
        categories={categories}
        categoriesFailed={categoriesFailed}
        onApply={applyFilters}
        onClear={clearFilters}
      />

      <ExportButton month={(filters.from || today).slice(0, 7)} />

      {notice && (
        <p role="status" className={noticeClass(notice.text)}>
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
            <EmptyState filters={shown} today={today} onAdd={() => setAdding(true)} onClear={clearFilters} />
          ) : (
            <>
              <TransactionTable rows={data.content} onEdit={setEditing} onDelete={setDeleting} />
              <Pager data={data} totalLabel={totalLabel(shown, categories)} onPage={goToPage} />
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

/**
 * The total of the result means something only when it holds one kind of money. Income and expense added
 * together would be a number nobody asked for, so the total shows when a type or a category is chosen.
 */
function totalLabel(filters: Filters, categories: Category[] | null): string | null {
  if (filters.type === 'EXPENSE') return 'Total expense'
  if (filters.type === 'INCOME') return 'Total income'
  const chosen = categories?.find((c) => String(c.id) === filters.categoryId)
  if (!chosen) return null
  return chosen.type === 'INCOME' ? 'Total income' : 'Total expense'
}

interface EmptyStateProps {
  filters: Filters
  today: string
  onAdd: () => void
  onClear: () => void
}

function EmptyState({ filters, today, onAdd, onClear }: EmptyStateProps) {
  const range = rangeKind(filters, today)

  if (narrowsList(filters) || range === 'custom') {
    return (
      <div className="card empty-state">
        <p>No transactions match these filters</p>
        <button type="button" className="btn-small" onClick={onClear}>
          Clear filters
        </button>
      </div>
    )
  }
  if (range === 'month') {
    return (
      <div className="card empty-state">
        <p>No transactions in {formatMonthYear(filters.from)} yet.</p>
        <div className="empty-actions">
          <button type="button" className="btn-small" onClick={onAdd}>
            Add a transaction
          </button>
          <button type="button" className="btn-small btn-secondary" onClick={onClear}>
            Show all transactions
          </button>
        </div>
      </div>
    )
  }
  return (
    <div className="card empty-state">
      <p>No transactions yet.</p>
      <button type="button" className="btn-small" onClick={onAdd}>
        Add your first transaction
      </button>
    </div>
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
          {rows.map((t, index) => {
            const startsDay = index === 0 || rows[index - 1].transactionDate !== t.transactionDate
            // Rows can look alike, so each button names its own row.
            const label = `${t.categoryName}, ${formatDate(t.transactionDate)}, ${formatSigned(t.amount, t.type)}`
            return (
              <tr key={t.id} className={startsDay ? 'day-start' : undefined}>
                <td className="tx-date">
                  <time dateTime={t.transactionDate}>{formatDate(t.transactionDate)}</time>
                </td>
                <td className="tx-category">
                  <span className={`category-badge ${t.type === 'INCOME' ? 'badge-income' : 'badge-expense'}`}>
                    <Icon name={categoryIcon(t.categoryName)} />
                  </span>
                  {t.categoryName}
                </td>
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

function Pager({
  data,
  totalLabel,
  onPage,
}: {
  data: TransactionPage
  totalLabel: string | null
  onPage: (page: number) => void
}) {
  const { page, totalPages, totalElements, totalAmount } = data
  return (
    <nav aria-label="Pages" className="pager">
      <span className="hint pager-summary">
        <span aria-live="polite">
          {totalElements} {totalElements === 1 ? 'transaction' : 'transactions'}
        </span>
        {totalLabel !== null && (
          <span>
            {totalLabel}: {formatMoney(totalAmount)}
          </span>
        )}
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
