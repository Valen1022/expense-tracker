import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { getMonthlySummary } from '../api/summary'
import type { MonthlySummary } from '../api/types'
import { useAuth } from '../auth/auth-context'
import CashFlow from '../components/CashFlow'
import CategoryChart from '../components/CategoryChart'
import BudgetPanel from '../components/BudgetPanel'
import DailyChart from '../components/DailyChart'
import ExpenseChange from '../components/ExpenseChange'
import Icon from '../components/Icon'
import MonthNav from '../components/MonthNav'
import TransactionFormModal from '../components/TransactionFormModal'
import { budgetNoticeText, noticeClass } from '../format/budgetNotice'
import { formatMonthYear, todayLocal } from '../format/date'
import { formatMoney } from '../format/money'
import { daysOf, monthOf, readMonth, shiftMonth } from './dashboardMonth'
import { NO_FILTERS, writeFilters } from './transactionFilters'

/** What the last request produced, tagged with the request and the month it answered, so a late answer is never shown for another month. */
interface Outcome {
  key: string
  month: string
  data?: MonthlySummary
  error?: string
}

/** The month at a glance: what came in, what went out and what is left, then where the expense went and on which days. */
export default function DashboardPage() {
  const { user } = useAuth()
  const [params, setParams] = useSearchParams()
  const today = todayLocal()
  const currentMonth = monthOf(today)
  const month = readMonth(params.get('month'), currentMonth)

  const [reloads, setReloads] = useState(0)
  const [outcome, setOutcome] = useState<Outcome | null>(null)
  const [adding, setAdding] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)

  const key = `${month}:${reloads}`
  useEffect(() => {
    let cancelled = false
    getMonthlySummary(month)
      .then((data) => {
        if (!cancelled) setOutcome({ key, month, data })
      })
      .catch((failure: unknown) => {
        if (!cancelled) {
          setOutcome({
            key,
            month,
            error: failure instanceof Error ? failure.message : 'Could not load your summary.',
          })
        }
      })
    return () => {
      cancelled = true
    }
  }, [month, key])

  // After a save the same month is loaded again and its old numbers stay until the new ones arrive.
  // Another month never shows the numbers of this one.
  const forThisMonth = outcome !== null && outcome.month === month
  const loading = outcome === null || outcome.key !== key
  const data = forThisMonth ? outcome.data : undefined
  const loadError = forThisMonth && !loading ? outcome.error : undefined

  function goTo(next: string) {
    setNotice(null)
    setParams(next === currentMonth ? {} : { month: next })
  }

  const previous = shiftMonth(month, -1)
  const label = formatMonthYear(month)
  const range = daysOf(month)
  const query = writeFilters({ ...NO_FILTERS, from: range.from, to: range.to }, 1, today).toString()
  const transactionsLink = query === '' ? '/transactions' : `/transactions?${query}`
  const isEmpty = data !== undefined && data.totalIncome === 0 && data.totalExpense === 0

  return (
    <>
      <div className="page-header">
        <h1>Dashboard</h1>
        <button type="button" className="btn-small" onClick={() => setAdding(true)}>
          Add transaction
        </button>
      </div>
      <p className="hint">Welcome, {user?.displayName}.</p>

      <MonthNav month={month} currentMonth={currentMonth} onChange={goTo} />

      {notice && (
        <p role="status" className={noticeClass(notice)}>
          {notice}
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

      {data !== undefined && (
        <section aria-label={`Summary for ${label}`} aria-busy={loading}>
          <dl className="summary-cards">
            <div className="card summary-card balance-card">
              <dt>Balance</dt>
              <dd className={data.balance < 0 ? 'is-expense' : undefined}>{formatMoney(data.balance)}</dd>
            </div>
            <div className="card summary-card income-card">
              <dt>
                <Icon name="down" />
                Income
              </dt>
              <dd className="is-income">{formatMoney(data.totalIncome)}</dd>
            </div>
            <div className="card summary-card expense-card">
              <dt>
                <Icon name="up" />
                Expense
              </dt>
              <dd className="is-expense">{formatMoney(data.totalExpense)}</dd>
              <ExpenseChange
                percent={data.expenseChangePercent}
                previousLabel={previous === null ? undefined : formatMonthYear(previous)}
              />
            </div>
          </dl>

          {isEmpty ? (
            <div className="card empty-state">
              <p>No transactions in {label} yet.</p>
              <button type="button" className="btn-small" onClick={() => setAdding(true)}>
                Add a transaction
              </button>
            </div>
          ) : (
            <>
              <CashFlow income={data.totalIncome} expense={data.totalExpense} />
              <div className="chart-grid">
                <CategoryChart shares={data.byCategory} monthLabel={label} />
                <DailyChart days={data.daily} monthLabel={label} />
              </div>
              <p>
                <Link to={transactionsLink}>See transactions of {label}</Link>
              </p>
            </>
          )}

          <BudgetPanel month={month} reloads={reloads} />
        </section>
      )}

      {adding && (
        <TransactionFormModal
          onClose={() => setAdding(false)}
          onSaved={(saved) => {
            setAdding(false)
            const warning = saved.budgetNotice ? ` ${budgetNoticeText(saved.budgetNotice)}` : ''
            setNotice(`Transaction saved.${warning}`)
            setReloads((n) => n + 1)
          }}
        />
      )}
    </>
  )
}

