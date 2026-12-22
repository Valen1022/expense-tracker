import { formatPercent } from '../format/percent'

interface Props {
  /** Null when the month before had no expense. */
  percent: number | null
  previousLabel?: string
}

/** How the expense compares with the month before. The arrow and the word carry the meaning, not only the colour. */
export default function ExpenseChange({ percent, previousLabel }: Props) {
  if (percent === null) {
    return <dd className="change">No previous data</dd>
  }
  const month = previousLabel ?? 'the month before'
  if (percent === 0) {
    return <dd className="change">No change from {month}</dd>
  }
  const up = percent > 0
  return (
    <dd className={up ? 'change is-expense' : 'change is-income'}>
      <span aria-hidden="true">{up ? '▲ ' : '▼ '}</span>
      {up ? 'Up' : 'Down'} {formatPercent(Math.abs(percent))} from {month}
    </dd>
  )
}
