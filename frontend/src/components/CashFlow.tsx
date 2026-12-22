import { formatMoney } from '../format/money'

/** Money in against money out, as two bars on the same scale. */
export default function CashFlow({ income, expense }: { income: number; expense: number }) {
  const largest = Math.max(income, expense)
  const width = (value: number) => ({ width: largest > 0 ? `${(value / largest) * 100}%` : '0%' })

  return (
    <section className="card cash-flow" aria-label="Cash flow">
      <h3>Cash flow</h3>
      <div className="flow-row">
        <span>Money in</span>
        <strong>{formatMoney(income)}</strong>
        <div className="flow-track" aria-hidden="true">
          <div className="flow-fill flow-in" style={width(income)} />
        </div>
      </div>
      <div className="flow-row">
        <span>Money out</span>
        <strong>{formatMoney(expense)}</strong>
        <div className="flow-track" aria-hidden="true">
          <div className="flow-fill flow-out" style={width(expense)} />
        </div>
      </div>
    </section>
  )
}
