import { describe, expect, it } from 'vitest'
import { formatDate, todayLocal } from './date'
import { formatAxisMoney, formatMoney, formatSigned } from './money'
import { formatPercent } from './percent'

/** Intl puts a no-break space after "Rp"; the tests compare with an ordinary one. */
const plain = (text: string) => text.replace(/\u00a0/g, ' ')

describe('formatMoney', () => {
  it('writes rupiah with a dot between thousands and no cents for whole amounts', () => {
    expect(plain(formatMoney(15000))).toBe('Rp 15.000')
    expect(plain(formatMoney(5000000))).toBe('Rp 5.000.000')
    expect(plain(formatMoney(0))).toBe('Rp 0')
  })

  it('shows two decimals, with a comma, only when the amount has a fraction', () => {
    expect(plain(formatMoney(1500.5))).toBe('Rp 1.500,50')
    expect(plain(formatMoney(0.01))).toBe('Rp 0,01')
  })

  it('formats the largest allowed amount without rounding', () => {
    expect(plain(formatMoney(999999999999.99))).toBe('Rp 999.999.999.999,99')
  })
})

describe('formatSigned', () => {
  it('puts a plus before income and a minus before expense', () => {
    expect(plain(formatSigned(5000000, 'INCOME'))).toBe('+Rp 5.000.000')
    expect(plain(formatSigned(15000, 'EXPENSE'))).toBe('-Rp 15.000')
  })
})

describe('formatDate', () => {
  it('reads the day as written, whatever the time zone', () => {
    expect(formatDate('2026-12-21')).toBe('21 Dec 2026')
    expect(formatDate('2026-01-01')).toBe('1 Jan 2026')
    expect(formatDate('2026-12-31')).toBe('31 Dec 2026')
  })

  it('returns text it cannot read unchanged', () => {
    expect(formatDate('soon')).toBe('soon')
  })
})

describe('todayLocal', () => {
  it('uses the local calendar day, with zero padding', () => {
    expect(todayLocal(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05')
    expect(todayLocal(new Date(2026, 11, 31, 0, 0))).toBe('2026-12-31')
  })
})

describe('formatPercent', () => {
  it('writes whole shares without decimals and others with a comma', () => {
    expect(formatPercent(40)).toBe('40%')
    expect(formatPercent(100)).toBe('100%')
    expect(formatPercent(0)).toBe('0%')
    expect(formatPercent(37.5)).toBe('37,5%')
    expect(formatPercent(28.57)).toBe('28,57%')
    expect(formatPercent(0.01)).toBe('0,01%')
  })
})

describe('formatAxisMoney', () => {
  it('shortens thousands and millions the Indonesian way', () => {
    expect(plain(formatAxisMoney(0))).toBe('0')
    expect(plain(formatAxisMoney(500000))).toBe('500 rb')
    expect(plain(formatAxisMoney(1500000))).toBe('1,5 jt')
    expect(plain(formatAxisMoney(4000000))).toBe('4 jt')
  })
})
