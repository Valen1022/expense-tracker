import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import ExpenseChange from './ExpenseChange'

function text(percent: number | null) {
  const { container } = render(<ExpenseChange percent={percent} previousLabel="November 2026" />)
  return container.textContent
}

describe('ExpenseChange (US-10)', () => {
  it('marks more spending with an up arrow and the word', () => {
    expect(text(11.43)).toBe('▲ Up 11,43% from November 2026')
  })

  it('marks less spending with a down arrow and drops the minus sign', () => {
    expect(text(-25)).toBe('▼ Down 25% from November 2026')
  })

  it('says so when nothing changed', () => {
    expect(text(0)).toBe('No change from November 2026')
  })

  it('says there is no previous data instead of a percentage (TC-26)', () => {
    render(<ExpenseChange percent={null} />)
    expect(screen.getByText('No previous data')).toBeInTheDocument()
  })
})
