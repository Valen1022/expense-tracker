import { describe, expect, it } from 'vitest'
import { daysOf, isSupportedMonth, monthOf, readMonth, shiftMonth } from './dashboardMonth'

describe('dashboardMonth', () => {
  it('cuts the month out of a date', () => {
    expect(monthOf('2026-12-21')).toBe('2026-12')
  })

  it('accepts only real months from 2000-01 to 2099-12', () => {
    for (const ok of ['2000-01', '2026-12', '2099-12', '2026-02']) expect(isSupportedMonth(ok)).toBe(true)
    for (const bad of ['1999-12', '2100-01', '2026-13', '2026-00', '2026-1', '26-12', '2026-12-01', '', 'abc', ' 2026-12', '2026-12 ']) {
      expect(isSupportedMonth(bad)).toBe(false)
    }
  })

  it('reads the month in the address, and falls back to the current one', () => {
    expect(readMonth('2026-11', '2026-12')).toBe('2026-11')
    expect(readMonth(null, '2026-12')).toBe('2026-12')
    expect(readMonth('2026-13', '2026-12')).toBe('2026-12')
    expect(readMonth('1999-01', '2026-12')).toBe('2026-12')
    expect(readMonth('', '2026-12')).toBe('2026-12')
  })

  it('steps a month back and forward, across the end of a year', () => {
    expect(shiftMonth('2026-12', -1)).toBe('2026-11')
    expect(shiftMonth('2026-12', 1)).toBe('2027-01')
    expect(shiftMonth('2027-01', -1)).toBe('2026-12')
    expect(shiftMonth('2026-01', -1)).toBe('2025-12')
    expect(shiftMonth('2026-06', 1)).toBe('2026-07')
  })

  it('has no month before the first or after the last one the server knows', () => {
    expect(shiftMonth('2000-01', -1)).toBeNull()
    expect(shiftMonth('2099-12', 1)).toBeNull()
    expect(shiftMonth('2000-01', 1)).toBe('2000-02')
    expect(shiftMonth('2099-12', -1)).toBe('2099-11')
  })

  it('gives the first and the last day of the month', () => {
    expect(daysOf('2026-12')).toEqual({ from: '2026-12-01', to: '2026-12-31' })
    expect(daysOf('2026-02')).toEqual({ from: '2026-02-01', to: '2026-02-28' })
    expect(daysOf('2028-02')).toEqual({ from: '2028-02-01', to: '2028-02-29' })
    expect(daysOf('2026-04')).toEqual({ from: '2026-04-01', to: '2026-04-30' })
  })
})
