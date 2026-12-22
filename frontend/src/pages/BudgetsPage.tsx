import { useEffect, useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { deleteBudget, listBudgets, saveBudget } from '../api/budgets'
import { listCategories } from '../api/categories'
import { ApiRequestError } from '../api/client'
import type { Budget, Category } from '../api/types'
import BudgetBar from '../components/BudgetBar'
import MonthNav from '../components/MonthNav'
import { formatMonthYear, todayLocal } from '../format/date'
import { monthOf, readMonth } from './dashboardMonth'
import { parseAmount } from './transactionValidation'

interface Loaded {
  month: string
  categories: Category[]
  budgets: Budget[]
}

/** One row per expense category: set its limit for the month and see how much is used. */
export default function BudgetsPage() {
  const [params, setParams] = useSearchParams()
  const currentMonth = monthOf(todayLocal())
  const month = readMonth(params.get('month'), currentMonth)

  const [reloads, setReloads] = useState(0)
  const [loaded, setLoaded] = useState<Loaded | null>(null)
  const [failure, setFailure] = useState<{ month: string; message: string } | null>(null)

  useEffect(() => {
    let cancelled = false
    Promise.all([listCategories({ includeArchived: true }), listBudgets(month)])
      .then(([categories, budgets]) => {
        if (cancelled) return
        setFailure(null)
        setLoaded({ month, categories, budgets })
      })
      .catch((error: unknown) => {
        if (cancelled) return
        setFailure({ month, message: error instanceof Error ? error.message : 'Could not load your budgets.' })
      })
    return () => {
      cancelled = true
    }
  }, [month, reloads])

  const data = loaded?.month === month ? loaded : null
  const error = failure?.month === month ? failure.message : null
  const rows = data
    ? data.categories
        .filter((c) => c.type === 'EXPENSE')
        .map((category) => ({ category, budget: data.budgets.find((b) => b.categoryId === category.id) }))
        .filter((row) => !row.category.archived || row.budget !== undefined)
    : []

  return (
    <>
      <div className="page-header">
        <h1>Budgets</h1>
      </div>
      <MonthNav
        month={month}
        currentMonth={currentMonth}
        onChange={(next) => setParams(next === currentMonth ? {} : { month: next })}
      />

      {error !== null && (
        <>
          <p role="alert" className="form-error banner-error">
            {error}
          </p>
          <button type="button" className="btn-small btn-secondary" onClick={() => setReloads((n) => n + 1)}>
            Try again
          </button>
        </>
      )}
      {data === null && error === null && (
        <p role="status" className="page-status">
          Loading…
        </p>
      )}
      {data !== null && (
        <ul className="budget-list" aria-label={`Budgets for ${formatMonthYear(month)}`}>
          {rows.map((row) => (
            <BudgetRow
              key={`${month}:${row.category.id}`}
              month={month}
              category={row.category}
              budget={row.budget}
              onChanged={() => setReloads((n) => n + 1)}
            />
          ))}
        </ul>
      )}
    </>
  )
}

interface RowProps {
  month: string
  category: Category
  budget: Budget | undefined
  onChanged: () => void
}

function BudgetRow({ month, category, budget, onChanged }: RowProps) {
  const [amount, setAmount] = useState(budget ? String(budget.amount) : '')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const id = `budget-${category.id}`

  async function run(action: () => Promise<unknown>) {
    setBusy(true)
    setError(null)
    try {
      await action()
      onChanged()
    } catch (failure) {
      const field = failure instanceof ApiRequestError ? failure.fieldErrors[0] : undefined
      setError(field ? `Amount ${field.message}` : failure instanceof Error ? failure.message : 'Could not save.')
    } finally {
      setBusy(false)
    }
  }

  function onSubmit(event: FormEvent) {
    event.preventDefault()
    const parsed = parseAmount(amount)
    if ('error' in parsed) {
      setError(parsed.error)
      return
    }
    void run(() => saveBudget(month, category.id, parsed.value))
  }

  return (
    <li className="card budget-row">
      <form onSubmit={onSubmit} noValidate className="budget-form">
        <label htmlFor={id}>
          Budget for {category.name}
          {category.archived && <span className="tag">Archived</span>}
        </label>
        <div className="budget-controls">
          <input
            id={id}
            inputMode="decimal"
            placeholder="No budget"
            value={amount}
            aria-invalid={error !== null}
            aria-describedby={error !== null ? `${id}-error` : undefined}
            onChange={(event) => setAmount(event.target.value)}
          />
          <button type="submit" className="btn-small" disabled={busy} aria-label={`Save budget for ${category.name}`}>
            Save
          </button>
          {budget && (
            <button
              type="button"
              className="btn-small btn-secondary"
              disabled={busy}
              aria-label={`Remove budget for ${category.name}`}
              onClick={() =>
                void run(async () => {
                  await deleteBudget(month, category.id)
                  setAmount('')
                })
              }
            >
              Remove
            </button>
          )}
        </div>
        {error !== null && (
          <p id={`${id}-error`} className="field-error" role="alert">
            {error}
          </p>
        )}
      </form>
      {budget && <BudgetBar budget={budget} />}
    </li>
  )
}
