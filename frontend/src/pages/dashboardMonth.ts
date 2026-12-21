import { monthRange } from '../format/date'

/** The first and the last month the server accepts. */
export const FIRST_MONTH = '2000-01'
export const LAST_MONTH = '2099-12'

const MONTH_SHAPE = /^\d{4}-(0[1-9]|1[0-2])$/

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/** "2026-12-21" becomes "2026-12". */
export function monthOf(isoDate: string): string {
  return isoDate.slice(0, 7)
}

export function isSupportedMonth(value: string): boolean {
  return MONTH_SHAPE.test(value) && value >= FIRST_MONTH && value <= LAST_MONTH
}

/** The month in the address, or the current one when there is none or it is no month the server knows. */
export function readMonth(value: string | null, currentMonth: string): string {
  return value !== null && isSupportedMonth(value) ? value : currentMonth
}

/** One month back or forward, staying inside the supported years. Null when there is no such month. */
export function shiftMonth(month: string, delta: -1 | 1): string | null {
  const [year, number] = month.split('-').map(Number)
  const index = year * 12 + (number - 1) + delta
  const next = `${Math.floor(index / 12)}-${pad((index % 12) + 1)}`
  return isSupportedMonth(next) ? next : null
}

/** The first and the last day of the month, for a link to that month's transactions. */
export function daysOf(month: string): { from: string; to: string } {
  return monthRange(`${month}-01`)
}
