import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { listBudgets } from '../api/budgets'
import type { Budget } from '../api/types'
import BudgetBar from './BudgetBar'

interface Props {
  month: string
  /** Changes after a save, so the figures are fetched again. */
  reloads: number
}

/** The month's budgets on the dashboard, with a way to the page that sets them. */
export default function BudgetPanel({ month, reloads }: Props) {
  const [outcome, setOutcome] = useState<{ month: string; budgets: Budget[] | null } | null>(null)

  useEffect(() => {
    let cancelled = false
    listBudgets(month)
      .then((budgets) => {
        if (!cancelled) setOutcome({ month, budgets })
      })
      .catch(() => {
        if (!cancelled) setOutcome({ month, budgets: null })
      })
    return () => {
      cancelled = true
    }
  }, [month, reloads])

  if (outcome === null || outcome.month !== month) return null

  const link = <Link to={`/budgets?month=${month}`}>Manage budgets</Link>
  return (
    <div className="card budget-panel">
      <h3>Budgets</h3>
      {outcome.budgets === null && <p className="form-error">Could not load your budgets.</p>}
      {outcome.budgets?.length === 0 && <p className="hint">No budgets for this month.</p>}
      {outcome.budgets !== null && outcome.budgets.length > 0 && (
        <ul className="budget-list">
          {outcome.budgets.map((budget) => (
            <li key={budget.categoryId}>
              <strong>{budget.categoryName}</strong>
              <BudgetBar budget={budget} />
            </li>
          ))}
        </ul>
      )}
      <p>{link}</p>
    </div>
  )
}
