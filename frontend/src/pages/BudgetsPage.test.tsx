import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Budget } from '../api/types'
import { errorBody, jsonResponse } from '../test/helpers'
import { fakeLedger, sentBodies } from '../test/fakeLedger'
import BudgetsPage from './BudgetsPage'

const FOOD: Budget = {
  categoryId: 1,
  categoryName: 'Food and drink',
  month: '2026-12',
  amount: 1000000,
  spent: 820000,
  remaining: 180000,
  percentUsed: 82,
  status: 'WARNING',
}

function renderPage(budgets: Budget[], extra: Parameters<typeof fakeLedger>[2] = {}) {
  const served = fakeLedger([], undefined, { 'GET /budgets?*': () => jsonResponse(200, budgets), ...extra })
  render(
    <MemoryRouter>
      <BudgetsPage />
    </MemoryRouter>,
  )
  return served
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 22, 12, 0, 0))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('BudgetsPage (US-11)', () => {
  it('lists the active expense categories and how much of each budget is used', async () => {
    renderPage([FOOD])

    expect(await screen.findByLabelText('Budget for Food and drink')).toHaveValue('1000000')
    expect(screen.getByLabelText('Budget for Transport')).toHaveValue('')
    expect(screen.queryByLabelText(/Salary|Old hobby/)).not.toBeInTheDocument()
    expect(screen.getByRole('progressbar', { name: 'Food and drink budget used' })).toHaveAttribute('aria-valuenow', '82')
    expect(screen.getByText(/Near the limit/)).toBeInTheDocument()
  })

  it('marks an exceeded budget in words and caps the bar', async () => {
    renderPage([{ ...FOOD, spent: 1200000, remaining: -200000, percentUsed: 120, status: 'OVER' }])

    expect(await screen.findByText(/Over budget/)).toBeInTheDocument()
    expect(screen.getByText(/Rp 200.000 over/)).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100')
  })

  it('saves a new amount for the month', async () => {
    const { api } = renderPage([], { 'PUT /budgets/2026-12/2': () => jsonResponse(200, FOOD) })
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Budget for Transport'), '500000')
    await user.click(screen.getByRole('button', { name: 'Save budget for Transport' }))

    await waitFor(() => expect(sentBodies(api, 'PUT', '/budgets/2026-12/2')).toEqual([{ amount: 500000 }]))
  })

  it('refuses a thousands dot without calling the server', async () => {
    const { api } = renderPage([])
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Budget for Transport'), '500.000')
    await user.click(screen.getByRole('button', { name: 'Save budget for Transport' }))

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(sentBodies(api, 'PUT', '/budgets/2026-12/2')).toEqual([])
  })

  it('shows the server message when a save fails', async () => {
    renderPage([], { 'PUT /budgets/2026-12/2': () => jsonResponse(404, errorBody(404, 'Category not found')) })
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Budget for Transport'), '1')
    await user.click(screen.getByRole('button', { name: 'Save budget for Transport' }))

    expect(await screen.findByText('Category not found')).toBeInTheDocument()
  })
})
