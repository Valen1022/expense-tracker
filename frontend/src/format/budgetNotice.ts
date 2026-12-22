import type { BudgetNotice } from '../api/types'
import { formatMonthYear } from './date'
import { formatPercent } from './percent'

/** The sentence shown after a save: it names the category and how much of its budget is used. */
export function budgetNoticeText(notice: BudgetNotice): string {
  const lead = notice.status === 'OVER' ? 'Over budget' : 'Near the limit'
  return `${lead}: ${notice.categoryName} has used ${formatPercent(notice.percentUsed)} of its budget for ${formatMonthYear(notice.month)}.`
}

/** A saved-message that carries a budget warning is shown in the warning colours. */
export function noticeClass(text: string): string {
  return /(Over budget|Near the limit):/.test(text) ? 'notice notice-warn' : 'notice'
}
