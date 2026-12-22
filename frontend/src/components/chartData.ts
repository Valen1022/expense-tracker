import type { DayExpense } from '../api/types'

/** How many colours the donut has before it starts again. The legend names every slice, so a repeat never hides which is which. */
export const COLOR_COUNT = 12

/** The class that gives a slice and its legend swatch the same colour. The colours themselves live in index.css. */
export function colorClass(index: number): string {
  return `chart-color-${index % COLOR_COUNT}`
}

/** "2026-12-05" becomes 5. */
export function dayOfMonth(isoDate: string): number {
  return Number(isoDate.slice(8, 10))
}

/**
 * The days named under the bars: the first, every fifth and the last. Thirty-one labels would not fit on a phone.
 * A fifth day that falls within two days of the last is left out so the last label has room.
 */
export function axisDays(daysInMonth: number): number[] {
  const days = [1]
  for (let day = 5; day <= daysInMonth - 3; day += 5) days.push(day)
  if (daysInMonth > 1) days.push(daysInMonth)
  return days
}

/** The day with the most spending, or null when nothing was spent. Of two equal days the earlier one counts. */
export function busiestDay(days: DayExpense[]): DayExpense | null {
  let best: DayExpense | null = null
  for (const day of days) {
    if (day.expense > 0 && (best === null || day.expense > best.expense)) best = day
  }
  return best
}

/**
 * The amounts printed beside the bars: zero and a few round steps (1, 2, 2.5 or 5 times a power of ten) up past the
 * largest day, never more than four steps. Recharts alone would pick steps such as 65 thousand.
 */
export function axisTicks(largest: number): number[] {
  if (!(largest > 0)) return [0]
  const power = Math.floor(Math.log10(largest)) - 1
  for (let exponent = power; ; exponent += 1) {
    for (const factor of [1, 2, 2.5, 5]) {
      const step = factor * 10 ** exponent
      const steps = Math.ceil(largest / step - 1e-9)
      if (steps <= 4) return Array.from({ length: steps + 1 }, (_, index) => index * step)
    }
  }
}
