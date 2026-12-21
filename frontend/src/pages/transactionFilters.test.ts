import { describe, expect, it } from 'vitest'
import {
  defaultFilters,
  dateProblem,
  isSupportedDate,
  narrowsList,
  NO_FILTERS,
  rangeKind,
  rangeProblem,
  readFilters,
  writeFilters,
  type Filters,
} from './transactionFilters'

const TODAY = '2026-12-21'

function read(query: string, today = TODAY) {
  return readFilters(new URLSearchParams(query), today)
}

describe('readFilters', () => {
  it('opens on the current month when the address names no dates', () => {
    expect(read('')).toEqual({ from: '2026-12-01', to: '2026-12-31', type: '', categoryId: '', q: '' })
    expect(read('page=2&type=INCOME')).toMatchObject({ from: '2026-12-01', to: '2026-12-31', type: 'INCOME' })
  })

  it('knows how long the month is, a leap February included', () => {
    expect(read('', '2028-02-10')).toMatchObject({ from: '2028-02-01', to: '2028-02-29' })
    expect(read('', '2027-02-10')).toMatchObject({ from: '2027-02-01', to: '2027-02-28' })
    expect(read('', '2026-11-30')).toMatchObject({ from: '2026-11-01', to: '2026-11-30' })
  })

  it('reads a range, and naming one date leaves the other end open', () => {
    expect(read('from=2026-11-05&to=2026-11-20')).toMatchObject({ from: '2026-11-05', to: '2026-11-20' })
    expect(read('from=2026-11-05')).toMatchObject({ from: '2026-11-05', to: '' })
    expect(read('to=2026-11-20')).toMatchObject({ from: '', to: '2026-11-20' })
  })

  it('reads empty dates as no limit, which is how Clear is written', () => {
    expect(read('from=&to=')).toMatchObject({ from: '', to: '' })
  })

  it('drops dates that are not real or outside 2000 to 2099', () => {
    for (const bad of ['2026-02-30', '2026-13-01', '1999-12-31', '2100-01-01', 'abc', '2026-1-1', '+10000-01-01', '0002-01-01']) {
      expect(read(`from=${bad}&to=2026-12-31`).from).toBe('')
    }
  })

  it('swaps a range written backwards', () => {
    expect(read('from=2026-12-31&to=2026-12-01')).toMatchObject({ from: '2026-12-01', to: '2026-12-31' })
  })

  it('accepts a type only by its exact name', () => {
    expect(read('type=EXPENSE').type).toBe('EXPENSE')
    expect(read('type=INCOME').type).toBe('INCOME')
    for (const bad of ['expense', 'SAVINGS', '']) expect(read(`type=${bad}`).type).toBe('')
  })

  it('accepts a category only as a positive whole number', () => {
    expect(read('categoryId=12').categoryId).toBe('12')
    for (const bad of ['0', '-1', 'abc', '1.5', '01', '1234567890123456', '']) expect(read(`categoryId=${bad}`).categoryId).toBe('')
  })

  it('trims the search word and cuts it at 255 characters', () => {
    expect(read('q=%20%20lunch%20').q).toBe('lunch')
    expect(read(`q=${'x'.repeat(300)}`).q).toHaveLength(255)
  })
})

describe('writeFilters', () => {
  it('leaves out everything that is the default, so a plain address stays plain', () => {
    expect(writeFilters(defaultFilters(TODAY), 1, TODAY).toString()).toBe('')
  })

  it('writes both dates, even empty ones, when the range is not this month', () => {
    expect(writeFilters(NO_FILTERS, 1, TODAY).toString()).toBe('from=&to=')
    expect(writeFilters({ ...NO_FILTERS, from: '2026-11-05' }, 1, TODAY).toString()).toBe('from=2026-11-05&to=')
  })

  it('writes the other filters and the page after the first one', () => {
    const filters: Filters = { ...defaultFilters(TODAY), type: 'EXPENSE', categoryId: '3', q: 'lunch box' }
    expect(writeFilters(filters, 2, TODAY).toString()).toBe('type=EXPENSE&categoryId=3&q=lunch+box&page=2')
    expect(writeFilters(filters, 1, TODAY).toString()).toBe('type=EXPENSE&categoryId=3&q=lunch+box')
  })

  it('gives back what it was given, for any mix of filters', () => {
    const samples: Filters[] = [
      defaultFilters(TODAY),
      NO_FILTERS,
      { from: '2026-11-05', to: '', type: '', categoryId: '', q: '' },
      { from: '', to: '2026-11-05', type: 'INCOME', categoryId: '', q: '' },
      { from: '2026-01-01', to: '2026-12-31', type: 'EXPENSE', categoryId: '17', q: '100% & more' },
    ]
    for (const filters of samples) {
      expect(readFilters(writeFilters(filters, 3, TODAY), TODAY)).toEqual(filters)
    }
  })
})

describe('what a set of filters is', () => {
  it('tells this month, all time and a custom range apart', () => {
    expect(rangeKind(defaultFilters(TODAY), TODAY)).toBe('month')
    expect(rangeKind(NO_FILTERS, TODAY)).toBe('all')
    expect(rangeKind({ ...NO_FILTERS, from: '2026-12-01' }, TODAY)).toBe('custom')
    expect(rangeKind({ ...defaultFilters(TODAY), to: '2026-12-15' }, TODAY)).toBe('custom')
  })

  it('says a type, a category or a search word narrows the list, and dates alone do not', () => {
    expect(narrowsList(defaultFilters(TODAY))).toBe(false)
    expect(narrowsList({ ...NO_FILTERS, type: 'INCOME' })).toBe(true)
    expect(narrowsList({ ...NO_FILTERS, categoryId: '4' })).toBe(true)
    expect(narrowsList({ ...NO_FILTERS, q: 'x' })).toBe(true)
  })
})

describe('the problems a date typed into the bar can have', () => {
  it('accepts an empty date and a date from 2000 to 2099', () => {
    expect(dateProblem('')).toBeNull()
    expect(dateProblem('2000-01-01')).toBeNull()
    expect(dateProblem('2099-12-31')).toBeNull()
    expect(isSupportedDate('2028-02-29')).toBe(true)
  })

  it('refuses years outside the range and days that do not exist', () => {
    expect(dateProblem('1999-12-31')).toBe('Use a date from 2000 to 2099')
    expect(dateProblem('2100-01-01')).toBe('Use a date from 2000 to 2099')
    expect(dateProblem('0202-12-01')).toBe('Use a date from 2000 to 2099')
    expect(isSupportedDate('2027-02-29')).toBe(false)
  })

  it('refuses an end before the start, and the same day is fine', () => {
    expect(rangeProblem('2026-12-10', '2026-12-01')).toBe('To must be on or after From')
    expect(rangeProblem('2026-12-10', '2026-12-10')).toBeNull()
    expect(rangeProblem('', '2026-12-01')).toBeNull()
    expect(rangeProblem('2026-12-10', '')).toBeNull()
  })
})
