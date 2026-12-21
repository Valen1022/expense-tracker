import { useEffect, useRef, useState } from 'react'
import type { Category, CategoryType } from '../api/types'
import { DATE_FIRST, DATE_LAST } from '../pages/transactionValidation'
import { dateProblem, rangeProblem, type Filters } from '../pages/transactionFilters'

/** How long typing must pause before the search is applied. */
export const SEARCH_DELAY_MS = 300

interface Props {
  /** What the address holds right now. The fields start from it; after that they are the user's own until the bar is rebuilt. */
  filters: Filters
  /** Null while loading. */
  categories: Category[] | null
  categoriesFailed: boolean
  onApply: (patch: Partial<Filters>) => void
  onClear: () => void
}

const TYPE_LABELS: Record<CategoryType, string> = { EXPENSE: 'Expense', INCOME: 'Income' }

function categoryLabel(category: Category): string {
  return category.archived ? `${category.name} (archived)` : category.name
}

/**
 * The filter bar of the Transactions page. Dates, type and category apply the moment they change; the search
 * waits for a short pause in typing, or for Enter. A date that cannot be used (a year outside 2000 to 2099, or
 * an end before the start) shows its problem and is not applied, so the list never goes blank halfway through typing a year.
 */
export default function TransactionFilterBar({ filters, categories, categoriesFailed, onApply, onClear }: Props) {
  const [from, setFrom] = useState(filters.from)
  const [to, setTo] = useState(filters.to)
  const [text, setText] = useState(filters.q)
  const timer = useRef<number | undefined>(undefined)
  // The search is applied after a delay, by which time the page may have moved on; the latest callback is the one to call.
  const latestApply = useRef(onApply)
  useEffect(() => {
    latestApply.current = onApply
  })
  useEffect(() => () => window.clearTimeout(timer.current), [])

  const fromProblem = dateProblem(from)
  const toProblem = dateProblem(to)
  const orderProblem = fromProblem === null && toProblem === null ? rangeProblem(from, to) : null

  function changeFrom(value: string) {
    setFrom(value)
    if (dateProblem(value) === null && rangeProblem(value, to) === null) onApply({ from: value })
  }

  function changeTo(value: string) {
    setTo(value)
    if (dateProblem(value) === null && rangeProblem(from, value) === null) onApply({ to: value })
  }

  function changeType(value: string) {
    const type = value === 'EXPENSE' || value === 'INCOME' ? value : ''
    const chosen = categories?.find((c) => String(c.id) === filters.categoryId)
    // A category of the other type could never match, so choosing a type lets it go.
    const keepCategory = chosen === undefined || type === '' || chosen.type === type
    onApply(keepCategory ? { type } : { type, categoryId: '' })
  }

  function changeSearch(value: string) {
    setText(value)
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(() => latestApply.current({ q: value.trim() }), SEARCH_DELAY_MS)
  }

  function searchNow() {
    window.clearTimeout(timer.current)
    onApply({ q: text.trim() })
  }

  const shownTypes: CategoryType[] = filters.type === '' ? ['EXPENSE', 'INCOME'] : [filters.type]
  const options = (categories ?? []).filter((c) => shownTypes.includes(c.type))
  const categoryValue = options.some((c) => String(c.id) === filters.categoryId) ? filters.categoryId : ''

  return (
    <form
      className="card filter-bar"
      aria-label="Filter transactions"
      onSubmit={(event) => {
        event.preventDefault()
        searchNow()
      }}
    >
      <div className="field">
        <label htmlFor="filter-from">From</label>
        <input
          id="filter-from"
          type="date"
          min={DATE_FIRST}
          max={DATE_LAST}
          value={from}
          aria-invalid={fromProblem !== null}
          aria-describedby={fromProblem ? 'filter-from-error' : undefined}
          onChange={(event) => changeFrom(event.target.value)}
        />
        {fromProblem && (
          <span id="filter-from-error" className="field-error">
            {fromProblem}
          </span>
        )}
      </div>

      <div className="field">
        <label htmlFor="filter-to">To</label>
        <input
          id="filter-to"
          type="date"
          min={DATE_FIRST}
          max={DATE_LAST}
          value={to}
          aria-invalid={toProblem !== null || orderProblem !== null}
          aria-describedby={toProblem || orderProblem ? 'filter-to-error' : undefined}
          onChange={(event) => changeTo(event.target.value)}
        />
        {(toProblem ?? orderProblem) && (
          <span id="filter-to-error" className="field-error">
            {toProblem ?? orderProblem}
          </span>
        )}
      </div>

      <div className="field">
        <label htmlFor="filter-type">Type</label>
        <select id="filter-type" value={filters.type} onChange={(event) => changeType(event.target.value)}>
          <option value="">All types</option>
          <option value="EXPENSE">Expense</option>
          <option value="INCOME">Income</option>
        </select>
      </div>

      <div className="field">
        <label htmlFor="filter-category">Category</label>
        <select
          id="filter-category"
          value={categoryValue}
          disabled={categories === null || categoriesFailed}
          aria-describedby={categoriesFailed ? 'filter-category-error' : undefined}
          onChange={(event) => onApply({ categoryId: event.target.value })}
        >
          <option value="">All categories</option>
          {shownTypes.length === 1
            ? options.map((c) => (
                <option key={c.id} value={c.id}>
                  {categoryLabel(c)}
                </option>
              ))
            : shownTypes.map((type) => (
                <optgroup key={type} label={TYPE_LABELS[type]}>
                  {options
                    .filter((c) => c.type === type)
                    .map((c) => (
                      <option key={c.id} value={c.id}>
                        {categoryLabel(c)}
                      </option>
                    ))}
                </optgroup>
              ))}
        </select>
        {categoriesFailed && (
          <span id="filter-category-error" className="field-error">
            Categories could not be loaded
          </span>
        )}
      </div>

      <div className="field field-search">
        <label htmlFor="filter-search">Search notes</label>
        <input
          id="filter-search"
          type="search"
          enterKeyHint="search"
          autoComplete="off"
          maxLength={255}
          value={text}
          onChange={(event) => changeSearch(event.target.value)}
        />
      </div>

      <div className="filter-actions">
        <button type="button" className="btn-small btn-secondary" onClick={onClear}>
          Clear
        </button>
      </div>
    </form>
  )
}
