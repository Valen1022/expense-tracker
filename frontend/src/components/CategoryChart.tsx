import { useId } from 'react'
import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts'
import type { CategoryShare } from '../api/types'
import { formatMoney } from '../format/money'
import { formatPercent } from '../format/percent'
import { colorClass } from './chartData'

interface TipProps {
  active?: boolean
  payload?: ReadonlyArray<{ payload?: unknown }>
}

/** What shows while the pointer is on a slice: the category, its amount and its share. */
export function CategoryTip({ active, payload }: TipProps) {
  const share = payload?.[0]?.payload as CategoryShare | undefined
  if (!active || share === undefined) return null
  return (
    <div className="chart-tip">
      <strong>{share.name}</strong>
      <span>
        {formatMoney(share.amount)} &middot; {formatPercent(share.percent)}
      </span>
    </div>
  )
}

/**
 * Where the month's expense went, as a donut with a legend. The legend carries every number in text,
 * so the drawing is only for the eye and is hidden from screen readers.
 */
export default function CategoryChart({ shares, monthLabel }: { shares: CategoryShare[]; monthLabel: string }) {
  const titleId = useId()

  return (
    <section className="card chart-card" aria-labelledby={titleId}>
      <h3 id={titleId}>Expense by category</h3>
      {shares.length === 0 ? (
        <p className="chart-empty">No expense in {monthLabel}.</p>
      ) : (
        <div className="donut">
          <div className="chart-box donut-box" aria-hidden="true">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart accessibilityLayer={false}>
                <Pie
                  data={shares}
                  dataKey="amount"
                  nameKey="name"
                  innerRadius="58%"
                  outerRadius="92%"
                  paddingAngle={shares.length > 1 ? 1 : 0}
                  rootTabIndex={-1}
                  isAnimationActive={false}
                >
                  {shares.map((share, index) => (
                    <Cell
                      key={share.categoryId}
                      className={`chart-slice ${colorClass(index)}${shares.length === 1 ? ' chart-slice-whole' : ''}`}
                    />
                  ))}
                </Pie>
                <Tooltip content={(props) => <CategoryTip active={props.active} payload={props.payload} />} />
              </PieChart>
            </ResponsiveContainer>
            <div className="donut-total">
              <span>Total</span>
              <strong>{formatMoney(shares.reduce((sum, share) => sum + share.amount, 0))}</strong>
            </div>
          </div>
          <ul className="chart-legend" aria-label="Share of each category">
            {shares.map((share, index) => (
              <li key={share.categoryId}>
                <span className={`swatch ${colorClass(index)}`} aria-hidden="true" />
                <span className="legend-name">{share.name}</span>
                <span className="legend-amount">{formatMoney(share.amount)}</span>
                <span className="legend-percent">{formatPercent(share.percent)}</span>
                <span className="legend-track" aria-hidden="true">
                  <span className={`legend-fill ${colorClass(index)}`} style={{ width: `${share.percent}%` }} />
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  )
}
