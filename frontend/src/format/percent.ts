const PERCENT = new Intl.NumberFormat('id-ID', { minimumFractionDigits: 0, maximumFractionDigits: 2 })

/** A share as Indonesians write it: "40%" or "28,57%". The server sends at most two decimals, and the shares of a month add up to 100. */
export function formatPercent(percent: number): string {
  return `${PERCENT.format(percent)}%`
}
