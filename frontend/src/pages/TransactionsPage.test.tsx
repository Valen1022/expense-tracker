import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { errorBody, jsonResponse, stubApi } from '../test/helpers'
import { CATEGORIES, fakeLedger, makeTransaction, sentBodies } from '../test/fakeLedger'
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

/** n transactions in December 2026, the month the tests run in, so the newest are the highest ids. */
function many(n: number) {
  return Array.from({ length: n }, (_, i) =>
    makeTransaction(i + 1, { transactionDate: `2026-12-${String((i % 28) + 1).padStart(2, '0')}` }),
  )
}

/** The page opens on the current month, so the tests need to know which month that is. */
beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 21, 12, 0, 0))
})

afterEach(() => {
  vi.useRealTimers()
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
    const text = rows.map((row) =>
      within(row)
        .getAllByRole('cell')
        .slice(0, 4)
        .map((c) => c.textContent?.replace(/\u00a0/g, ' ')),
    )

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
    renderPage('/transactions?from=&to=')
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
    const month = 'from=2026-12-01&to=2026-12-31'
    expect(
      api.mock.calls.map(([url]) => String(url).replace(/^.*\/api\/v1/, '')).filter((url) => url.startsWith('/transactions?')),
    ).toEqual([
      `/transactions?${month}&page=1`,
      `/transactions?${month}&page=2`,
      `/transactions?${month}&page=3`,
      `/transactions?${month}&page=2`,
      `/transactions?${month}&page=1`,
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
      'GET /transactions?*': () => {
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

    const listCalls = api.mock.calls.filter(([url]) => String(url).includes('/transactions?'))
    expect(listCalls).toHaveLength(1)
  })

  // ------------------------------------------------------------------------------ edit and delete

  const LUNCH = () => makeTransaction(1, { transactionDate: '2026-12-20', note: 'Lunch', amount: 15000 })
  const SALARY = () => makeTransaction(2, { transactionDate: '2026-12-21', categoryId: 4, amount: 5000000, note: 'December pay' })

  it('edits a transaction: the form opens with its values, a save replaces it, and the list shows the change', async () => {
    const { api } = fakeLedger([LUNCH(), SALARY()])
    // All dates, because the edit moves the lunch into November, out of the month the page opens on.
    renderPage('/transactions?from=&to=')
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Edit Food and drink, 20 Dec 2026/ }))
    const dialog = screen.getByRole('dialog', { name: 'Edit transaction' })
    await within(dialog).findByRole('option', { name: 'Transport' })
    expect(within(dialog).getByLabelText('Amount (IDR)')).toHaveValue('15000')
    expect(within(dialog).getByLabelText('Date')).toHaveValue('2026-12-20')
    expect(within(dialog).getByLabelText('Category')).toHaveValue('1')
    expect(within(dialog).getByLabelText('Note (optional)')).toHaveValue('Lunch')

    await user.clear(within(dialog).getByLabelText('Amount (IDR)'))
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '17500')
    fireEvent.change(within(dialog).getByLabelText('Date'), { target: { value: '2026-11-30' } })
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Transport')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Transaction updated.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentBodies(api, 'PUT', '/transactions/1')).toEqual([
      { categoryId: 2, amount: 17500, transactionDate: '2026-11-30', note: 'Lunch' },
    ])
    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
    expect(rows).toHaveLength(2)
    expect(rows[0]).toHaveTextContent('21 Dec 2026')
    expect(rows[1]).toHaveTextContent(/30 Nov 2026\s*Transport\s*Lunch\s*-Rp\s17\.500/)
  })

  it('leaves the transaction alone when the edit is cancelled', async () => {
    const { api } = fakeLedger([LUNCH()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Edit Food and drink/ }))
    await screen.findByRole('dialog', { name: 'Edit transaction' })
    await user.clear(screen.getByLabelText('Amount (IDR)'))
    await user.type(screen.getByLabelText('Amount (IDR)'), '999')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentBodies(api, 'PUT', '/transactions/1')).toEqual([])
    expect(screen.getByText(/-Rp\s15\.000/)).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('asks before deleting and deletes nothing when the user cancels (TC-12, cancel)', async () => {
    const { api } = fakeLedger([LUNCH(), SALARY()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    const dialog = screen.getByRole('dialog', { name: 'Delete transaction?' })
    expect(dialog).toHaveTextContent(/-Rp\s15\.000/)
    expect(dialog).toHaveTextContent('Food and drink')
    expect(dialog).toHaveTextContent('20 Dec 2026')
    expect(dialog).toHaveTextContent('Lunch')
    expect(within(dialog).getByRole('button', { name: 'Cancel' })).toHaveFocus()

    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(api.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'DELETE')).toHaveLength(0)
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(3)
    expect(screen.getByRole('button', { name: /^Delete Food and drink/ })).toHaveFocus()
  })

  it('does not delete when Enter or Escape is pressed on the confirmation', async () => {
    const { api } = fakeLedger([LUNCH()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.keyboard('{Enter}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(api.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'DELETE')).toHaveLength(0)
    expect(screen.getByText('Lunch')).toBeInTheDocument()
  })

  it('deletes after confirmation, drops the row, says so, and puts the focus on the heading (TC-12, confirm)', async () => {
    const { api } = fakeLedger([LUNCH(), SALARY()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('Transaction deleted.')).toBeInTheDocument()
    await vi.waitFor(() => expect(screen.queryByText('Lunch')).not.toBeInTheDocument())
    expect(screen.getByText('December pay')).toBeInTheDocument()
    expect(screen.getByText('1 transaction')).toBeInTheDocument()
    expect(api.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'DELETE')).toHaveLength(1)
    expect(screen.getByRole('heading', { name: 'Transactions' })).toHaveFocus()
  })

  it('goes back to the empty state after the last transaction is deleted', async () => {
    fakeLedger([LUNCH()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('No transactions in December 2026 yet.')).toBeInTheDocument()
  })

  it('steps back a page when the only row on the last page is deleted', async () => {
    fakeLedger(many(41))
    renderPage('/transactions?page=3')
    const user = userEvent.setup()
    expect(await screen.findByText('Page 3 of 3')).toBeInTheDocument()
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(2)

    await user.click(screen.getByRole('button', { name: /^Delete / }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent('/transactions?page=2')
    expect(screen.getByText('40 transactions')).toBeInTheDocument()
  })

  it('keeps the dialog and the row when the server fails, and says why', async () => {
    fakeLedger([LUNCH()], CATEGORIES, { 'DELETE /transactions/1': () => jsonResponse(500, errorBody(500, 'Unexpected error')) })
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent('Unexpected error')
    expect(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' })).toBeEnabled()
    expect(within(screen.getByRole('table')).getByText('Lunch')).toBeInTheDocument()
  })

  it('treats a transaction that is already gone as deleted and refreshes the list', async () => {
    const { rows } = fakeLedger([LUNCH(), SALARY()])
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch')
    rows.splice(0, 1) // deleted from another tab in the meantime

    await user.click(screen.getByRole('button', { name: /^Delete Food and drink/ }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('That transaction was already deleted.')).toBeInTheDocument()
    await vi.waitFor(() => expect(screen.queryByText('Lunch')).not.toBeInTheDocument())
  })

  it('gives every Edit and Delete button the name of its own row', async () => {
    fakeLedger([LUNCH(), SALARY()])
    renderPage()
    await screen.findByText('Lunch')

    const names = screen.getAllByRole('button', { name: /^(Edit|Delete) / }).map((b) => b.getAttribute('aria-label')?.replace(/\u00a0/g, ' '))

    expect(names).toEqual([
      'Edit Salary, 21 Dec 2026, +Rp 5.000.000',
      'Delete Salary, 21 Dec 2026, +Rp 5.000.000',
      'Edit Food and drink, 20 Dec 2026, -Rp 15.000',
      'Delete Food and drink, 20 Dec 2026, -Rp 15.000',
    ])
  })
})
