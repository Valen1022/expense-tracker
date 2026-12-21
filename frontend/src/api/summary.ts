import { apiFetch } from './client'
import type { MonthlySummary } from './types'

/** The month is yyyy-MM, from 2000-01 to 2099-12. */
export function getMonthlySummary(month: string): Promise<MonthlySummary> {
  return apiFetch<MonthlySummary>(`/summary/monthly?month=${encodeURIComponent(month)}`)
}
