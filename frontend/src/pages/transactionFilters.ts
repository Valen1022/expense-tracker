import type { CategoryType } from '../api/types'
import { monthRange, todayLocal } from '../format/date'
import { DATE_FIRST, DATE_LAST } from './transactionValidation'

/**
 * What narrows the Transactions list. Dates are YYYY-MM-DD, and an empty date means no limit on that
 * side. The page opens on the current month, so with no address parameters the dates are that month.
 */
export interface Filters {
  from: string
  to: string
  type: '' | CategoryType
  categoryId: string
  q: string
}

/** Every filter off, all dates included. This is what Clear gives. */
export const NO_FILTERS: Filters = { from: '', to: '', type: '', categoryId: '', q: '' }

const SEARCH_MAX = 255

export function defaultFilters(today: string = todayLocal()): Filters {
  return { ...NO_FILTERS, ...monthRange(today) }
}

/** A real calendar date between 2000 and 2099, the range the server accepts. */
export function isSupportedDate(text: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text)) return false
  const [year, month, day] = text.split('-').map(Number)
  const date = new Date(year, month - 1, day)
  const isReal = date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day
  return isReal && text >= DATE_FIRST && text <= DATE_LAST
}

/**
 * The filters an address holds. A value that makes no sense is dropped rather than sent to the server, and a
 * range written the wrong way round is swapped. Naming either date takes both from the address, so
 * "from=2026-12-01" alone means December 1st onwards and not "December 1st to the end of this month".
 */
export function readFilters(params: URLSearchParams, today: string = todayLocal()): Filters {
  let { from, to } = defaultFilters(today)
  if (params.has('from') || params.has('to')) {
    const wantedFrom = params.get('from') ?? ''
    const wantedTo = params.get('to') ?? ''
    from = isSupportedDate(wantedFrom) ? wantedFrom : ''
    to = isSupportedDate(wantedTo) ? wantedTo : ''
    if (from !== '' && to !== '' && from > to) [from, to] = [to, from]
  }
  const type = params.get('type')
  const categoryId = params.get('categoryId') ?? ''
  return {
    from,
    to,
    type: type === 'EXPENSE' || type === 'INCOME' ? type : '',
    categoryId: /^[1-9]\d{0,14}$/.test(categoryId) ? categoryId : '',
    q: (params.get('q') ?? '').trim().slice(0, SEARCH_MAX),
  }
}

/** The address for a set of filters and a page. What is the default is left out, so a plain /transactions stays plain. */
export function writeFilters(filters: Filters, page = 1, today: string = todayLocal()): URLSearchParams {
  const params = new URLSearchParams()
  const standard = defaultFilters(today)
  if (filters.from !== standard.from || filters.to !== standard.to) {
    // Both are written, even an empty one, so "no limit" can be told apart from "this month".
    params.set('from', filters.from)
    params.set('to', filters.to)
  }
  if (filters.type !== '') params.set('type', filters.type)
  if (filters.categoryId !== '') params.set('categoryId', filters.categoryId)
  if (filters.q !== '') params.set('q', filters.q)
  if (page > 1) params.set('page', String(page))
  return params
}

/** Why a date typed into the bar cannot be used yet, or null when it can (an empty date is fine). */
export function dateProblem(text: string): string | null {
  if (text === '' || isSupportedDate(text)) return null
  return 'Use a date from 2000 to 2099'
}

export function rangeProblem(from: string, to: string): string | null {
  return from !== '' && to !== '' && from > to ? 'To must be on or after From' : null
}

/** True when a type, a category or a search word is set. */
export function narrowsList(filters: Filters): boolean {
  return filters.type !== '' || filters.categoryId !== '' || filters.q !== ''
}

/** The dates of the filters against the two ranges that need no explaining: this month and all time. */
export function rangeKind(filters: Filters, today: string = todayLocal()): 'month' | 'all' | 'custom' {
  const standard = defaultFilters(today)
  if (filters.from === standard.from && filters.to === standard.to) return 'month'
  if (filters.from === '' && filters.to === '') return 'all'
  return 'custom'
}
