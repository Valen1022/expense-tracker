const SHORT_DATE = new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })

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
