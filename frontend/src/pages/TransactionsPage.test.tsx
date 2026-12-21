import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { errorBody, jsonResponse, stubApi } from '../test/helpers'
import { fakeLedger, makeTransaction, sentBodies } from '../test/fakeLedger'
import TransactionsPage from './TransactionsPage'

function Where() {
  const { pathname, search } = useLocation()
  return <p data-testid="where">{pathname + search}</p>
}

function renderPage(path = '/transactions') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/transactions" element={<TransactionsPage />} />
      </Routes>
      <Where />
    </MemoryRouter>,
  )
}

/** n transactions, one per day from 1 Jan 2026, so the newest are the highest ids. */
function many(n: number) {
  return Array.from({ length: n }, (_, i) =>
    makeTransaction(i + 1, { transactionDate: `2026-${String(1 + Math.floor(i / 28)).padStart(2, '0')}-${String((i % 28) + 1).padStart(2, '0')}` }),
  )
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('TransactionsPage', () => {
  it('lists date, category, note and a signed amount, income apart from expense', async () => {
    fakeLedger([
      makeTransaction(1, { transactionDate: '2026-12-20', note: 'Lunch', amount: 15000 }),
      makeTransaction(2, { transactionDate: '2026-12-21', categoryId: 4, amount: 5000000, note: 'December pay' }),
      makeTransaction(3, { transactionDate: '2026-12-19', categoryId: 2, amount: 1500.5, note: null }),
    ])
    renderPage()

    const table = await screen.findByRole('table', { name: 'Your transactions, newest first' })
    const rows = within(table).getAllByRole('row').slice(1)
    const text = rows.map((row) => within(row).getAllByRole('cell').map((c) => c.textContent?.replace(/\u00a0/g, ' ')))

    expect(text).toEqual([
      ['21 Dec 2026', 'Salary', 'December pay', '+Rp 5.000.000'],
      ['20 Dec 2026', 'Food and drink', 'Lunch', '-Rp 15.000'],
      ['19 Dec 2026', 'Transport', '', '-Rp 1.500,50'],
    ])
    expect(within(table).getByText('+Rp 5.000.000')).toHaveClass('is-income')
    expect(within(table).getByText('-Rp 15.000')).toHaveClass('is-expense')
    expect(screen.getByText('3 transactions')).toBeInTheDocument()
  })

  it('shows an empty state with a way to add the first transaction', async () => {
    fakeLedger([])
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByText('No transactions yet.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add your first transaction' }))

    expect(screen.getByRole('dialog', { name: 'Add transaction' })).toBeInTheDocument()
  })

  it('pages through 45 rows, 20 at a time, and keeps the page in the address', async () => {
    const api = fakeLedger(many(45)).api
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument()
    expect(screen.getByText('45 transactions')).toBeInTheDocument()
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(21)
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 2 of 3')).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent('/transactions?page=2')

    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(6)
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Previous' }))
    await user.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent(/^\/transactions$/)
    expect(api.mock.calls.map(([url]) => String(url).replace(/^.*\/api\/v1/, ''))).toEqual([
      '/transactions?page=1',
      '/transactions?page=2',
      '/transactions?page=3',
      '/transactions?page=2',
      '/transactions?page=1',
    ])
  })

  it('opens on the page named in the address', async () => {
    fakeLedger(many(45))
    renderPage('/transactions?page=3')

    expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
  })

  it.each(['abc', '0', '-2', '1.5', ''])('treats page=%s as page 1', async (value) => {
    fakeLedger(many(45))
    renderPage(`/transactions?page=${value}`)

    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument()
  })

  it('steps back to the last page when the address names a page past the end', async () => {
    fakeLedger(many(45))
    renderPage('/transactions?page=9')

    expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent('/transactions?page=3')
  })

  it('adds a transaction from the dialog, confirms it, and shows it in the list', async () => {
    const { api } = fakeLedger([makeTransaction(1, { transactionDate: '2026-12-01', note: 'Old' })])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Old')

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Transport' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '45000')
    fireEvent.change(within(dialog).getByLabelText('Date'), { target: { value: '2026-12-21' } })
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Transport')
    await user.type(within(dialog).getByLabelText('Note (optional)'), 'Ojek')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Ojek')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Transaction saved.')
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([
      { categoryId: 2, amount: 45000, transactionDate: '2026-12-21', note: 'Ojek' },
    ])
    const dates = within(screen.getByRole('table'))
      .getAllByRole('cell')
      .filter((c) => c.className === 'tx-date')
      .map((c) => c.textContent)
    expect(dates).toEqual(['21 Dec 2026', '1 Dec 2026'])
  })

  it('shows a failed load with a retry that works', async () => {
    let calls = 0
    const rows = [makeTransaction(1, { note: 'Back again' })]
    stubApi({
      'GET /transactions?page=1': () => {
        calls += 1
        return calls === 1
          ? jsonResponse(500, errorBody(500, 'Unexpected error'))
          : jsonResponse(200, { content: rows, page: 1, size: 20, totalElements: 1, totalPages: 1, totalAmount: 10000 })
      },
    })
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByRole('alert')).toHaveTextContent('Unexpected error')
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Back again')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('does not call the list again just because the dialog opens and closes', async () => {
    const { api } = fakeLedger([makeTransaction(1, { note: 'Once' })])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Once')

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    await user.keyboard('{Escape}')

    const listCalls = api.mock.calls.filter(([url]) => String(url).includes('/transactions?page='))
    expect(listCalls).toHaveLength(1)
  })
})
