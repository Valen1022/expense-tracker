import { describe, expect, it } from 'vitest'
import { colorClass, COLOR_COUNT } from './chartData'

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
