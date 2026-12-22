import type { Budget } from '../api/types'
import { formatMoney } from '../format/money'
import { formatPercent } from '../format/percent'

const STATUS_TEXT = { OK: '', WARNING: 'Near the limit', OVER: 'Over budget' } as const

/** How much of one budget is used. The status is written out, so colour is not the only signal. */
export default function BudgetBar({ budget }: { budget: Budget }) {
  const status = STATUS_TEXT[budget.status]
  const over = budget.remaining < 0
  return (
    <div className={`budget-usage is-${budget.status.toLowerCase()}`}>
      <div
        className="budget-track"
        role="progressbar"
        aria-label={`${budget.categoryName} budget used`}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={Math.min(budget.percentUsed, 100)}
        aria-valuetext={`${formatPercent(budget.percentUsed)} used`}
      >
        <div className="budget-fill" style={{ width: `${Math.min(budget.percentUsed, 100)}%` }} />
      </div>
      <p className="budget-figures">
        <span>
          {formatMoney(budget.spent)} of {formatMoney(budget.amount)} ({formatPercent(budget.percentUsed)})
        </span>
        <span>
          {over ? `${formatMoney(-budget.remaining)} over` : `${formatMoney(budget.remaining)} left`}
          {status !== '' && <strong className="budget-status">{` · ${status}`}</strong>}
        </span>
      </p>
    </div>
  )
}
