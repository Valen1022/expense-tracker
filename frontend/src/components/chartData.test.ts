import { describe, expect, it } from 'vitest'
import { axisDays, axisTicks, busiestDay, colorClass, COLOR_COUNT, dayOfMonth } from './chartData'

describe('dayOfMonth', () => {
  it('reads the day from the date as written', () => {
    expect(dayOfMonth('2026-12-05')).toBe(5)
    expect(dayOfMonth('2026-12-31')).toBe(31)
    expect(dayOfMonth('2027-02-01')).toBe(1)
  })
})

describe('axisDays', () => {
  it.each([
    [28, [1, 5, 10, 15, 20, 25, 28]],
    [29, [1, 5, 10, 15, 20, 25, 29]],
    [30, [1, 5, 10, 15, 20, 25, 30]],
    [31, [1, 5, 10, 15, 20, 25, 31]],
  ])('names the first day, every fifth and the last in a month of %i days', (length, expected) => {
    expect(axisDays(length)).toEqual(expected)
  })

  it('leaves out a fifth day that would sit on top of the last label', () => {
    expect(axisDays(27)).toEqual([1, 5, 10, 15, 20, 27])
    expect(axisDays(7)).toEqual([1, 7])
  })
})

describe('busiestDay', () => {
  const day = (date: string, expense: number) => ({ date, expense })

  it('is null when nothing was spent', () => {
    expect(busiestDay([])).toBeNull()
    expect(busiestDay([day('2026-12-01', 0), day('2026-12-02', 0)])).toBeNull()
  })

  it('picks the day with the most spending', () => {
    const days = [day('2026-12-01', 10), day('2026-12-02', 300.5), day('2026-12-03', 120)]
    expect(busiestDay(days)).toEqual(day('2026-12-02', 300.5))
  })

  it('takes the earlier of two equal days', () => {
    const days = [day('2026-12-01', 5), day('2026-12-09', 90), day('2026-12-20', 90)]
    expect(busiestDay(days)?.date).toBe('2026-12-09')
  })
})

describe('axisTicks', () => {
  it.each([
    [250000, [0, 100000, 200000, 300000]],
    [80000, [0, 20000, 40000, 60000, 80000]],
    [400000, [0, 100000, 200000, 300000, 400000]],
    [1500000, [0, 500000, 1000000, 1500000]],
    [3120000, [0, 1000000, 2000000, 3000000, 4000000]],
    [4000, [0, 1000, 2000, 3000, 4000]],
    [1, [0, 0.25, 0.5, 0.75, 1]],
  ])('uses round steps for a largest day of %d', (largest, expected) => {
    expect(axisTicks(largest)).toEqual(expected)
  })

  it('always reaches past the largest day with at most four steps', () => {
    for (const largest of [0.4, 7, 999, 12345, 250000.5, 999999.99, 5000000, 123456789]) {
      const ticks = axisTicks(largest)
      expect(ticks[0]).toBe(0)
      expect(ticks[ticks.length - 1]).toBeGreaterThanOrEqual(largest)
      expect(ticks.length).toBeLessThanOrEqual(5)
      expect([...ticks].sort((a, b) => a - b)).toEqual(ticks)
    }
  })

  it('has only the zero line when there is nothing to draw', () => {
    expect(axisTicks(0)).toEqual([0])
    expect(axisTicks(-5)).toEqual([0])
    expect(axisTicks(Number.NaN)).toEqual([0])
  })
})

describe('colorClass', () => {
  it('gives each of the first colours its own class', () => {
    const classes = Array.from({ length: COLOR_COUNT }, (_, index) => colorClass(index))
    expect(new Set(classes).size).toBe(COLOR_COUNT)
    expect(classes[0]).toBe('chart-color-0')
  })

  it('starts again after the last colour', () => {
    expect(colorClass(COLOR_COUNT)).toBe(colorClass(0))
    expect(colorClass(COLOR_COUNT + 3)).toBe(colorClass(3))
  })
})
