import { useId } from 'react'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { DayExpense } from '../api/types'
import { formatDate } from '../format/date'
import { formatAxisMoney, formatMoney } from '../format/money'
import { axisDays, axisTicks, busiestDay, dayOfMonth } from './chartData'

interface TipProps {
  active?: boolean
  payload?: ReadonlyArray<{ payload?: unknown }>
}

/** What shows while the pointer is on a bar: the date and what was spent that day. */
export function DayTip({ active, payload }: TipProps) {
  const day = payload?.[0]?.payload as DayExpense | undefined
  if (!active || day === undefined) return null
  return (
    <div className="chart-tip">
      <strong>{formatDate(day.date)}</strong>
      <span>{formatMoney(day.expense)}</span>
    </div>
  )
}

/** One bar for every day of the month, so a day without spending shows as an empty slot, not a gap in the row. */
export default function DailyChart({ days, monthLabel }: { days: DayExpense[]; monthLabel: string }) {
  const titleId = useId()
  const busiest = busiestDay(days)
  const data = days.map((day) => ({ ...day, day: dayOfMonth(day.date) }))
  const ticks = axisTicks(busiest?.expense ?? 0)

  return (
    <section className="card chart-card" aria-labelledby={titleId}>
      <h3 id={titleId}>Spending per day</h3>
      {busiest === null ? (
        <p className="chart-empty">No expense in {monthLabel}.</p>
      ) : (
        <>
          <div className="chart-box bars-box" role="group" aria-label={`Expense for each day of ${monthLabel}`}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data} margin={{ top: 8, right: 8, bottom: 0, left: 0 }}>
                <CartesianGrid vertical={false} className="chart-grid-lines" />
                <XAxis dataKey="day" ticks={axisDays(days.length)} interval={0} tickLine={false} />
                <YAxis
                  ticks={ticks}
                  domain={[0, ticks[ticks.length - 1]]}
                  tickFormatter={formatAxisMoney}
                  width={52}
                  tickLine={false}
                  axisLine={false}
                />
                <Tooltip
                  cursor={{ className: 'chart-cursor' }}
                  content={(props) => <DayTip active={props.active} payload={props.payload} />}
                />
                <Bar dataKey="expense" className="chart-bar" radius={[3, 3, 0, 0]} isAnimationActive={false} />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <p className="chart-caption">
            Highest day: {formatDate(busiest.date)}, {formatMoney(busiest.expense)}.
          </p>
        </>
      )}
    </section>
  )
}
