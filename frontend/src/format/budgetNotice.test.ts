import { describe, expect, it } from 'vitest'
import { budgetNoticeText, noticeClass } from './budgetNotice'

const BASE = { categoryId: 1, categoryName: 'Food and drink', month: '2026-12' }

describe('budgetNoticeText (US-12)', () => {
  it('names the category, the percentage and the month', () => {
    expect(budgetNoticeText({ ...BASE, percentUsed: 82.5, status: 'WARNING' })).toBe(
      'Near the limit: Food and drink has used 82,5% of its budget for December 2026.',
    )
  })

  it('says when the budget is exceeded', () => {
    expect(budgetNoticeText({ ...BASE, percentUsed: 120, status: 'OVER' })).toMatch(/^Over budget: .* 120%/)
  })
})

describe('noticeClass', () => {
  it('uses the warning colours only for a message with a budget warning', () => {
    expect(noticeClass('Transaction saved.')).toBe('notice')
    expect(noticeClass('Transaction saved. Near the limit: x')).toBe('notice notice-warn')
    expect(noticeClass('Transaction updated. Over budget: x')).toBe('notice notice-warn')
  })
})
