import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { CategoryShare, DayExpense } from '../api/types'
import CategoryChart, { CategoryTip } from './CategoryChart'
import DailyChart, { DayTip } from './DailyChart'

/** Intl puts a no-break space after "Rp" and in "100 rb"; the tests compare with an ordinary one. */
const plain = (text: string | null) => (text ?? '').replace(/\u00a0/g, ' ')

const SHARES: CategoryShare[] = [
  { categoryId: 1, name: 'Food and drink', amount: 1248000, percent: 40 },
  { categoryId: 2, name: 'Shopping', amount: 1185600, percent: 38 },
  { categoryId: 3, name: 'Transport', amount: 686400, percent: 22 },
]

/** Every day of a month, with 0 where nothing is given: the shape the server sends. */
function days(year: number, month: number, spending: Record<number, number> = {}): DayExpense[] {
  const length = new Date(year, month, 0).getDate()
  return Array.from({ length }, (_, index) => ({
    date: `${year}-${String(month).padStart(2, '0')}-${String(index + 1).padStart(2, '0')}`,
    expense: spending[index + 1] ?? 0,
  }))
}

function slices(container: HTMLElement): Element[] {
  return [...container.querySelectorAll('.recharts-sector')]
}

function bars(container: HTMLElement): Element[] {
  return [...container.querySelectorAll('.recharts-bar-rectangle path')]
}

function labels(container: HTMLElement, axis: 'xAxis' | 'yAxis'): string[] {
  return [...container.querySelectorAll(`.recharts-${axis}-tick-labels .recharts-cartesian-axis-tick-value`)].map((label) =>
    plain(label.textContent),
  )
}

describe('CategoryChart', () => {
  it('draws one slice for each category', () => {
    const { container } = render(<CategoryChart shares={SHARES} monthLabel="December 2026" />)

    expect(screen.getByRole('heading', { name: 'Expense by category' })).toBeInTheDocument()
    expect(slices(container)).toHaveLength(3)
  })

  it('lists every category with its amount and share, as text', () => {
    render(<CategoryChart shares={SHARES} monthLabel="December 2026" />)

    const rows = within(screen.getByRole('list', { name: 'Share of each category' })).getAllByRole('listitem')
    expect(rows.map((row) => plain(row.textContent))).toEqual([
      'Food and drinkRp 1.248.00040%',
      'ShoppingRp 1.185.60038%',
      'TransportRp 686.40022%',
    ])
  })

  it('writes a share with decimals the way the server sends it', () => {
    render(
      <CategoryChart
        shares={[
          { categoryId: 1, name: 'Shopping', amount: 250000, percent: 56.82 },
          { categoryId: 2, name: 'Food and drink', amount: 165000, percent: 37.5 },
          { categoryId: 3, name: 'Transport', amount: 25000, percent: 5.68 },
        ]}
        monthLabel="December 2026"
      />,
    )

    const rows = within(screen.getByRole('list')).getAllByRole('listitem')
    expect(rows[0]).toHaveTextContent('56,82%')
    expect(rows[1]).toHaveTextContent('37,5%')
    expect(rows[2]).toHaveTextContent('5,68%')
  })

  it('gives a slice and its legend entry the same colour', () => {
    const { container } = render(<CategoryChart shares={SHARES} monthLabel="December 2026" />)

    const swatches = [...container.querySelectorAll('.swatch')]
    expect(swatches).toHaveLength(3)
    slices(container).forEach((slice, index) => {
      const colour = [...swatches[index].classList].find((name) => name.startsWith('chart-color-'))
      expect(colour).toBe(`chart-color-${index}`)
      expect(slice).toHaveClass(colour as string)
    })
  })

  it('starts the colours again after twelve categories', () => {
    const many = Array.from({ length: 13 }, (_, index) => ({
      categoryId: index + 1,
      name: `Category ${index + 1}`,
      amount: 100 - index,
      percent: 7.69,
    }))
    const { container } = render(<CategoryChart shares={many} monthLabel="December 2026" />)

    const drawn = slices(container)
    expect(drawn).toHaveLength(13)
    expect(drawn[12]).toHaveClass('chart-color-0')
    expect(drawn[11]).toHaveClass('chart-color-11')
  })

  it('draws a single category as one whole ring without a seam', () => {
    const { container } = render(
      <CategoryChart shares={[{ categoryId: 1, name: 'Food and drink', amount: 80000, percent: 100 }]} monthLabel="November 2026" />,
    )

    expect(slices(container)).toHaveLength(1)
    expect(slices(container)[0]).toHaveClass('chart-slice-whole')
    expect(screen.getByRole('listitem')).toHaveTextContent('100%')
  })

  it('keeps the seam between slices when there are several', () => {
    const { container } = render(<CategoryChart shares={SHARES} monthLabel="December 2026" />)

    slices(container).forEach((slice) => expect(slice).not.toHaveClass('chart-slice-whole'))
  })

  it('says there is no expense instead of drawing a chart', () => {
    const { container } = render(<CategoryChart shares={[]} monthLabel="October 2026" />)

    expect(screen.getByRole('heading', { name: 'Expense by category' })).toBeInTheDocument()
    expect(screen.getByText('No expense in October 2026.')).toBeInTheDocument()
    expect(container.querySelector('svg')).toBeNull()
    expect(screen.queryByRole('list')).not.toBeInTheDocument()
  })

  it('hides the drawing from screen readers and out of the tab order, since the legend says the same', () => {
    const { container } = render(<CategoryChart shares={SHARES} monthLabel="December 2026" />)

    const drawing = container.querySelector('.chart-box') as HTMLElement
    expect(drawing).toHaveAttribute('aria-hidden', 'true')
    expect(drawing.querySelectorAll('[tabindex="0"], a, button, input')).toHaveLength(0)
  })
})

describe('CategoryTip', () => {
  it('names the category and gives its amount and share', () => {
    render(<CategoryTip active payload={[{ payload: SHARES[0] }]} />)

    expect(screen.getByText('Food and drink')).toBeInTheDocument()
    expect(plain(screen.getByText(/Rp/).textContent)).toBe('Rp 1.248.000 · 40%')
  })

  it('shows nothing when the pointer is on no slice', () => {
    const { container: idle } = render(<CategoryTip active={false} payload={[{ payload: SHARES[0] }]} />)
    const { container: empty } = render(<CategoryTip active payload={[]} />)

    expect(idle).toBeEmptyDOMElement()
    expect(empty).toBeEmptyDOMElement()
  })
})

describe('DailyChart', () => {
  it('names the first day, every fifth day and the last day under the bars', () => {
    const { container } = render(<DailyChart days={days(2026, 12, { 5: 250000 })} monthLabel="December 2026" />)

    expect(screen.getByRole('heading', { name: 'Spending per day' })).toBeInTheDocument()
    expect(labels(container, 'xAxis')).toEqual(['1', '5', '10', '15', '20', '25', '31'])
  })

  it('ends on the last day of a short month', () => {
    const { container } = render(<DailyChart days={days(2027, 2, { 28: 10000 })} monthLabel="February 2027" />)

    expect(labels(container, 'xAxis')).toEqual(['1', '5', '10', '15', '20', '25', '28'])
  })

  it('gives every day of the month a slot of its own, with or without spending', () => {
    const { container } = render(<DailyChart days={days(2026, 12, { 1: 100, 2: 100, 31: 100 })} monthLabel="December 2026" />)

    const left = bars(container).map((bar) => Number(bar.getAttribute('x')))
    expect(left).toHaveLength(3)
    // Day 1 to day 2 is one slot; day 2 to day 31 is twenty-nine slots, so the thirty days without bars still take room.
    expect((left[2] - left[1]) / (left[1] - left[0])).toBeCloseTo(29, 0)
  })

  it('makes a bar as tall as its amount', () => {
    const { container } = render(<DailyChart days={days(2026, 12, { 3: 250000, 9: 125000 })} monthLabel="December 2026" />)

    const heights = bars(container).map((bar) => Number(bar.getAttribute('height')))
    expect(heights).toHaveLength(2)
    expect(heights[0] / heights[1]).toBeCloseTo(2, 1)
  })

  it('prints round amounts beside the bars', () => {
    const { container } = render(<DailyChart days={days(2026, 12, { 31: 250000 })} monthLabel="December 2026" />)

    expect(labels(container, 'yAxis')).toEqual(['0', '100 rb', '200 rb', '300 rb'])
  })

  it('names the busiest day under the chart', () => {
    render(<DailyChart days={days(2026, 12, { 2: 45000, 14: 145000, 31: 250000 })} monthLabel="December 2026" />)

    expect(plain(screen.getByText(/Highest day/).textContent)).toBe('Highest day: 31 Dec 2026, Rp 250.000.')
  })

  it('says there is no expense instead of drawing a chart', () => {
    const { container } = render(<DailyChart days={days(2026, 10)} monthLabel="October 2026" />)

    expect(screen.getByRole('heading', { name: 'Spending per day' })).toBeInTheDocument()
    expect(screen.getByText('No expense in October 2026.')).toBeInTheDocument()
    expect(container.querySelector('svg')).toBeNull()
    expect(screen.queryByText(/Highest day/)).not.toBeInTheDocument()
  })

  it('labels the chart with the month it shows', () => {
    render(<DailyChart days={days(2026, 12, { 5: 1 })} monthLabel="December 2026" />)

    expect(screen.getByRole('group', { name: 'Expense for each day of December 2026' })).toBeInTheDocument()
  })
})

describe('DayTip', () => {
  it('gives the date and what was spent that day', () => {
    render(<DayTip active payload={[{ payload: { date: '2026-12-21', expense: 250000 } }]} />)

    expect(screen.getByText('21 Dec 2026')).toBeInTheDocument()
    expect(plain(screen.getByText(/Rp/).textContent)).toBe('Rp 250.000')
  })

  it('says Rp 0 for a day without spending', () => {
    render(<DayTip active payload={[{ payload: { date: '2026-12-03', expense: 0 } }]} />)

    expect(screen.getByText('3 Dec 2026')).toBeInTheDocument()
    expect(plain(screen.getByText(/Rp/).textContent)).toBe('Rp 0')
  })

  it('shows nothing when the pointer is on no bar', () => {
    const { container: idle } = render(<DayTip active={false} payload={[{ payload: { date: '2026-12-03', expense: 5 } }]} />)
    const { container: empty } = render(<DayTip active />)

    expect(idle).toBeEmptyDOMElement()
    expect(empty).toBeEmptyDOMElement()
  })
})
