import { formatMonthYear } from '../format/date'
import { shiftMonth } from '../pages/dashboardMonth'

interface Props {
  month: string
  currentMonth: string
  onChange: (month: string) => void
}

/** Previous and next month, and a way back to the current one. */
export default function MonthNav({ month, currentMonth, onChange }: Props) {
  const previous = shiftMonth(month, -1)
  const next = shiftMonth(month, 1)
  return (
    <nav className="month-nav" aria-label="Month">
      <button
        type="button"
        className="btn-small btn-secondary"
        aria-label="Previous month"
        disabled={previous === null}
        onClick={() => previous !== null && onChange(previous)}
      >
        &lsaquo;
      </button>
      <h2 className="month-label" aria-live="polite">
        {formatMonthYear(month)}
      </h2>
      <button
        type="button"
        className="btn-small btn-secondary"
        aria-label="Next month"
        disabled={next === null}
        onClick={() => next !== null && onChange(next)}
      >
        &rsaquo;
      </button>
      {month !== currentMonth && (
        <button type="button" className="btn-small btn-secondary" onClick={() => onChange(currentMonth)}>
          This month
        </button>
      )}
    </nav>
  )
}
