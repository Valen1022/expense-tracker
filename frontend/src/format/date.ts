const SHORT_DATE = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
const MONTH_YEAR = new Intl.DateTimeFormat('en-GB', { month: 'long', year: 'numeric' })

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/** Today in the browser's own time zone as YYYY-MM-DD. toISOString would give the UTC day, which is wrong near midnight. */
export function todayLocal(now: Date = new Date()): string {
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

/** "2026-12-21" becomes "21 Dec 2026". The parts are read directly so no time zone can shift the day. */
export function formatDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  if (!year || !month || !day) return isoDate
  return SHORT_DATE.format(new Date(year, month - 1, day))
}

/** "2026-12-01" or "2026-12" becomes "December 2026". */
export function formatMonthYear(isoDate: string): string {
  const [year, month] = isoDate.split('-').map(Number)
  if (!year || !month) return isoDate
  return MONTH_YEAR.format(new Date(year, month - 1, 1))
}

/** The first and the last day of the month that holds the date, as YYYY-MM-DD. */
export function monthRange(isoDate: string): { from: string; to: string } {
  const [year, month] = isoDate.split('-').map(Number)
  const lastDay = new Date(year, month, 0).getDate()
  return { from: `${year}-${pad(month)}-01`, to: `${year}-${pad(month)}-${pad(lastDay)}` }
}
