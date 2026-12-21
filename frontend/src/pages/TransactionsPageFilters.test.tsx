import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { errorBody, jsonResponse } from '../test/helpers'
import { fakeLedger, makeTransaction } from '../test/fakeLedger'
import TransactionsPage from './TransactionsPage'

function Where() {
  const { pathname, search } = useLocation()
  return <p data-testid="where">{pathname + search}</p>
}

function renderPage(path = '/transactions') {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Link to="/transactions">Transactions link</Link>
      <Routes>
        <Route path="/transactions" element={<TransactionsPage />} />
      </Routes>
      <Where />
    </MemoryRouter>,
  )
}

// Food and drink (1) and Transport (2) are expenses, Salary (4) is income; "today" is 21 Dec 2026.
const LUNCH = () => makeTransaction(1, { transactionDate: '2026-12-20', note: 'Lunch with team', amount: 45000 })
const COFFEE = () => makeTransaction(2, { transactionDate: '2026-12-19', note: 'Coffee', amount: 15000 })
const RIDE = () => makeTransaction(3, { transactionDate: '2026-12-18', categoryId: 2, note: 'Ojek to lunch spot', amount: 20000 })
const PAY = () => makeTransaction(4, { transactionDate: '2026-12-01', categoryId: 4, note: 'December pay', amount: 5000000 })
const OLD = () => makeTransaction(5, { transactionDate: '2026-11-15', note: 'November lunch', amount: 30000 })
const LEDGER = () => [LUNCH(), COFFEE(), RIDE(), PAY(), OLD()]

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 21, 12, 0, 0))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

/** The notes in the table, top to bottom. */
function notesShown(): string[] {
  const table = screen.queryByRole('table')
  if (!table) return []
  return within(table)
    .getAllByRole('row')
    .slice(1)
    .map((row) => within(row).getAllByRole('cell')[2].textContent ?? '')
}

/** The addresses the list was asked for, without the /api/v1 start. */
function listRequests(api: ReturnType<typeof fakeLedger>['api']): string[] {
  return api.mock.calls
    .map(([url]) => String(url).replace(/^.*\/api\/v1/, ''))
    .filter((url) => url.startsWith('/transactions?'))
}

const where = () => screen.getByTestId('where')

async function categorySelect() {
  const select = screen.getByLabelText('Category')
  await waitFor(() => expect(select).toBeEnabled())
  return select
}

describe('the filter bar', () => {
  it('opens on the current month: only that month is asked for and shown, with no total', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()

    await screen.findByText('Lunch with team')

    expect(notesShown()).toEqual(['Lunch with team', 'Coffee', 'Ojek to lunch spot', 'December pay'])
    expect(listRequests(api)).toEqual(['/transactions?from=2026-12-01&to=2026-12-31&page=1'])
    expect(screen.getByLabelText('From')).toHaveValue('2026-12-01')
    expect(screen.getByLabelText('To')).toHaveValue('2026-12-31')
    expect(screen.getByLabelText('Type')).toHaveValue('')
    expect(screen.getByLabelText('Search notes')).toHaveValue('')
    // The month is the default, so it stays out of the address.
    expect(where()).toHaveTextContent(/^\/transactions$/)
    // Income and expense added up would mean nothing, so no total shows.
    expect(screen.queryByText(/^Total/)).not.toBeInTheDocument()
    expect(screen.getByText('4 transactions')).toBeInTheDocument()
  })

  it('every field has a label, and the form is named', async () => {
    fakeLedger(LEDGER())
    renderPage()
    await screen.findByText('Lunch with team')

    const form = screen.getByRole('form', { name: 'Filter transactions' })
    for (const label of ['From', 'To', 'Type', 'Category', 'Search notes']) {
      expect(within(form).getByLabelText(label)).toBeInTheDocument()
    }
    expect(within(form).getByRole('button', { name: 'Clear' })).toBeInTheDocument()
  })

  it('filters by type at once, writes it into the address and shows the total of that type', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.selectOptions(screen.getByLabelText('Type'), 'Expense')
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Coffee', 'Ojek to lunch spot']))

    expect(where()).toHaveTextContent(/^\/transactions\?type=EXPENSE$/)
    expect(listRequests(api).at(-1)).toBe('/transactions?from=2026-12-01&to=2026-12-31&type=EXPENSE&page=1')
    expect(screen.getByText(/Total expense:\s*Rp\s80\.000/)).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Type'), 'Income')
    await waitFor(() => expect(notesShown()).toEqual(['December pay']))
    expect(screen.getByText(/Total income:\s*Rp\s5\.000\.000/)).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Type'), 'All types')
    await waitFor(() => expect(notesShown()).toHaveLength(4))
    expect(screen.queryByText(/^Total/)).not.toBeInTheDocument()
    expect(where()).toHaveTextContent(/^\/transactions$/)
  })

  it('keeps describing the rows on screen while the answer to a new filter is on its way', async () => {
    let release: (response: Response) => void = () => {}
    const { api } = fakeLedger(LEDGER())
    // Answers like the ledger, except that the list for Income waits until the test lets it go.
    const answer = api.getMockImplementation()!
    api.mockImplementation((input, init) => {
      if (!String(input).includes('type=INCOME')) return answer(input, init)
      return new Promise<Response>((resolve) => {
        release = resolve
      })
    })
    renderPage('/transactions?type=EXPENSE')
    const user = userEvent.setup()
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Coffee', 'Ojek to lunch spot']))
    expect(screen.getByText(/Total expense:\s*Rp\s80\.000/)).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Type'), 'Income')
    await waitFor(() => expect(listRequests(api).at(-1)).toContain('type=INCOME'))

    // The address and the bar say Income already, but the rows are still the expenses, and so is their total.
    expect(screen.getByLabelText('Type')).toHaveValue('INCOME')
    expect(notesShown()).toEqual(['Lunch with team', 'Coffee', 'Ojek to lunch spot'])
    expect(screen.getByText(/Total expense:\s*Rp\s80\.000/)).toBeInTheDocument()
    expect(screen.queryByText(/Total income/)).not.toBeInTheDocument()

    release(
      jsonResponse(200, {
        content: [{ ...PAY(), categoryName: 'Salary', type: 'INCOME' }],
        page: 1,
        size: 20,
        totalElements: 1,
        totalPages: 1,
        totalAmount: 5000000,
      }),
    )
    await waitFor(() => expect(screen.getByText(/Total income:\s*Rp\s5\.000\.000/)).toBeInTheDocument())
    expect(screen.queryByText(/Total expense/)).not.toBeInTheDocument()
  })

  it('lists the categories of the chosen type, archived ones included and marked', async () => {
    fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    const category = await categorySelect()

    const names = () => within(category).getAllByRole('option').map((o) => o.textContent)
    expect(names()).toEqual(['All categories', 'Food and drink', 'Transport', 'Old hobby (archived)', 'Salary'])
    expect(within(category).getAllByRole('group').map((g) => g.getAttribute('label'))).toEqual(['Expense', 'Income'])

    await user.selectOptions(screen.getByLabelText('Type'), 'Income')
    await waitFor(() => expect(names()).toEqual(['All categories', 'Salary']))
    expect(within(category).queryByRole('group')).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Type'), 'Expense')
    await waitFor(() => expect(names()).toEqual(['All categories', 'Food and drink', 'Transport', 'Old hobby (archived)']))
  })

  it('filters by category, and the total then follows the type of that category', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.selectOptions(await categorySelect(), 'Transport')

    await waitFor(() => expect(notesShown()).toEqual(['Ojek to lunch spot']))
    expect(where()).toHaveTextContent(/^\/transactions\?categoryId=2$/)
    expect(listRequests(api).at(-1)).toContain('&categoryId=2&')
    expect(screen.getByText(/Total expense:\s*Rp\s20\.000/)).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Category'), 'Salary')
    await waitFor(() => expect(notesShown()).toEqual(['December pay']))
    expect(screen.getByText(/Total income:\s*Rp\s5\.000\.000/)).toBeInTheDocument()
  })

  it('lets go of a category when the chosen type could never contain it', async () => {
    fakeLedger(LEDGER())
    renderPage('/transactions?categoryId=2')
    const user = userEvent.setup()
    await waitFor(() => expect(notesShown()).toEqual(['Ojek to lunch spot']))

    await user.selectOptions(screen.getByLabelText('Type'), 'Income')

    await waitFor(() => expect(notesShown()).toEqual(['December pay']))
    expect(where()).toHaveTextContent(/^\/transactions\?type=INCOME$/)
    expect(screen.getByLabelText('Category')).toHaveValue('')
  })

  it('keeps a category when the type chosen is its own', async () => {
    fakeLedger(LEDGER())
    renderPage('/transactions?categoryId=2')
    const user = userEvent.setup()
    await waitFor(() => expect(notesShown()).toEqual(['Ojek to lunch spot']))

    await user.selectOptions(screen.getByLabelText('Type'), 'Expense')

    await waitFor(() => expect(where()).toHaveTextContent('type=EXPENSE'))
    expect(where()).toHaveTextContent('categoryId=2')
    expect(notesShown()).toEqual(['Ojek to lunch spot'])
  })

  it('searches after a pause in typing, once, with the word as typed', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.type(screen.getByLabelText('Search notes'), 'LUNCH')

    // Nothing is asked for while the typing goes on.
    expect(listRequests(api)).toHaveLength(1)
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Ojek to lunch spot']))
    expect(listRequests(api)).toHaveLength(2)
    expect(listRequests(api)[1]).toContain('&q=LUNCH&')
    expect(where()).toHaveTextContent(/^\/transactions\?q=LUNCH$/)
    expect(screen.getByLabelText('Search notes')).toHaveValue('LUNCH')
  })

  it('applies the search at once on Enter', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.type(screen.getByLabelText('Search notes'), 'coffee{Enter}')

    // Coffee is in the list before the search too, so wait for the other rows to go.
    await waitFor(() => expect(notesShown()).toEqual(['Coffee']))
    expect(listRequests(api)).toHaveLength(2)
    expect(listRequests(api)[1]).toContain('&q=coffee&')
  })

  it('does not lose a filter chosen while a search is still waiting to be applied', async () => {
    fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.type(screen.getByLabelText('Search notes'), 'lunch')
    await user.selectOptions(screen.getByLabelText('Type'), 'Expense')
    await waitFor(() => expect(where()).toHaveTextContent('q=lunch'))

    expect(where()).toHaveTextContent('type=EXPENSE')
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Ojek to lunch spot']))
    expect(screen.getByLabelText('Search notes')).toHaveValue('lunch')
  })

  it('keeps what is typed while the address catches up with an earlier part of it', async () => {
    fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.type(screen.getByLabelText('Search notes'), 'lun')
    await waitFor(() => expect(where()).toHaveTextContent('q=lun'))
    await user.type(screen.getByLabelText('Search notes'), 'ch')

    expect(screen.getByLabelText('Search notes')).toHaveValue('lunch')
    await waitFor(() => expect(where()).toHaveTextContent('q=lunch'))
    expect(screen.getByLabelText('Search notes')).toHaveValue('lunch')
  })

  it('filters by a date range, either end of it counting', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    await screen.findByText('Lunch with team')

    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2026-12-19' } })
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Coffee']))
    expect(where()).toHaveTextContent(/^\/transactions\?from=2026-12-19&to=2026-12-31$/)

    fireEvent.change(screen.getByLabelText('To'), { target: { value: '2026-12-19' } })
    await waitFor(() => expect(notesShown()).toEqual(['Coffee']))
    expect(listRequests(api).at(-1)).toBe('/transactions?from=2026-12-19&to=2026-12-19&page=1')
  })

  it('treats an emptied date as no limit', async () => {
    fakeLedger(LEDGER())
    renderPage()
    await screen.findByText('Lunch with team')

    fireEvent.change(screen.getByLabelText('From'), { target: { value: '' } })

    await waitFor(() => expect(notesShown()).toContain('Lunch with team'))
    expect(where()).toHaveTextContent(/^\/transactions\?from=&to=2026-12-31$/)
  })

  it('shows what is wrong with a date and applies nothing until it is fixed', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    await screen.findByText('Lunch with team')
    const from = screen.getByLabelText('From')

    fireEvent.change(from, { target: { value: '2100-01-01' } })

    expect(screen.getByText('Use a date from 2000 to 2099')).toBeInTheDocument()
    expect(from).toHaveAttribute('aria-invalid', 'true')
    expect(from).toHaveAccessibleDescription('Use a date from 2000 to 2099')
    expect(listRequests(api)).toHaveLength(1)
    expect(where()).toHaveTextContent(/^\/transactions$/)
    expect(notesShown()).toHaveLength(4)

    fireEvent.change(from, { target: { value: '2026-12-19' } })

    expect(screen.queryByText('Use a date from 2000 to 2099')).not.toBeInTheDocument()
    expect(from).toHaveAttribute('aria-invalid', 'false')
    await waitFor(() => expect(notesShown()).toEqual(['Lunch with team', 'Coffee']))
  })

  it('refuses an end before the start and says so on the To field', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    await screen.findByText('Lunch with team')

    fireEvent.change(screen.getByLabelText('From'), { target: { value: '2027-01-05' } })

    const to = screen.getByLabelText('To')
    expect(screen.getByText('To must be on or after From')).toBeInTheDocument()
    expect(to).toHaveAttribute('aria-invalid', 'true')
    expect(to).toHaveAccessibleDescription('To must be on or after From')
    expect(listRequests(api)).toHaveLength(1)
  })

  it('reads every filter from the address, and shows each in its field', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage('/transactions?from=2026-11-01&to=2026-11-30&type=EXPENSE&categoryId=1&q=lunch')

    await waitFor(() => expect(notesShown()).toEqual(['November lunch']))

    expect(screen.getByLabelText('From')).toHaveValue('2026-11-01')
    expect(screen.getByLabelText('To')).toHaveValue('2026-11-30')
    expect(screen.getByLabelText('Type')).toHaveValue('EXPENSE')
    expect(screen.getByLabelText('Search notes')).toHaveValue('lunch')
    await waitFor(() => expect(screen.getByLabelText('Category')).toHaveValue('1'))
    expect(listRequests(api)[0]).toBe('/transactions?from=2026-11-01&to=2026-11-30&categoryId=1&type=EXPENSE&q=lunch&page=1')
    expect(screen.getByText(/Total expense:\s*Rp\s30\.000/)).toBeInTheDocument()
  })

  it('ignores a category in the address that is not one of the user\'s', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage('/transactions?categoryId=999')

    await waitFor(() => expect(listRequests(api).at(-1)).not.toContain('categoryId'))
    await waitFor(() => expect(notesShown()).toHaveLength(4))
    expect(screen.getByLabelText('Category')).toHaveValue('')
  })

  it('goes back to page 1 when a filter changes, and keeps the filters while paging', async () => {
    const rows = Array.from({ length: 45 }, (_, i) =>
      makeTransaction(i + 1, { transactionDate: `2026-12-${String((i % 28) + 1).padStart(2, '0')}`, note: `Row ${i + 1}` }),
    )
    fakeLedger(rows)
    renderPage('/transactions?type=EXPENSE')
    const user = userEvent.setup()
    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument()
    expect(screen.getByText(/Total expense:\s*Rp\s450\.000/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Page 2 of 3')).toBeInTheDocument()
    expect(where()).toHaveTextContent(/^\/transactions\?type=EXPENSE&page=2$/)

    await user.selectOptions(screen.getByLabelText('Type'), 'All types')

    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument()
    expect(where()).toHaveTextContent(/^\/transactions$/)
  })

  it('steps back to the last page of a narrower result, keeping the filters', async () => {
    const rows = Array.from({ length: 45 }, (_, i) =>
      makeTransaction(i + 1, { transactionDate: '2026-12-10', note: i < 5 ? 'Row' : 'Other' }),
    )
    fakeLedger(rows)
    renderPage('/transactions?q=row&page=3')

    expect(await screen.findByText('Page 1 of 1')).toBeInTheDocument()
    expect(where()).toHaveTextContent(/^\/transactions\?q=row$/)
  })
})

describe('Clear and the empty states', () => {
  it('shows the empty result with a button that clears the filters (TC-16)', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    await user.type(screen.getByLabelText('Search notes'), 'sushi{Enter}')

    expect(await screen.findByText('No transactions match these filters')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Clear filters' }))

    await waitFor(() => expect(notesShown()).toHaveLength(5))
    expect(notesShown()).toContain('November lunch')
    expect(where()).toHaveTextContent(/^\/transactions\?from=&to=$/)
    expect(screen.getByLabelText('Search notes')).toHaveValue('')
    expect(screen.getByLabelText('From')).toHaveValue('')
    expect(screen.getByLabelText('To')).toHaveValue('')
    expect(listRequests(api).at(-1)).toBe('/transactions?page=1')
  })

  it('clears every field with the Clear button in the bar', async () => {
    fakeLedger(LEDGER())
    renderPage('/transactions?type=EXPENSE&q=lunch&categoryId=1&from=2026-12-05&to=2026-12-25')
    const user = userEvent.setup()
    await waitFor(() => expect(screen.getByLabelText('Category')).toHaveValue('1'))

    await user.click(screen.getByRole('button', { name: 'Clear' }))

    await waitFor(() => expect(notesShown()).toHaveLength(5))
    expect(screen.getByLabelText('Type')).toHaveValue('')
    expect(screen.getByLabelText('Category')).toHaveValue('')
    expect(screen.getByLabelText('Search notes')).toHaveValue('')
    expect(screen.getByLabelText('From')).toHaveValue('')
    expect(where()).toHaveTextContent(/^\/transactions\?from=&to=$/)
  })

  it('says there is nothing in an empty month and offers to add or to show everything', async () => {
    fakeLedger([OLD()])
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByText('No transactions in December 2026 yet.')).toBeInTheDocument()
    expect(screen.queryByText('No transactions match these filters')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add a transaction' }))
    expect(screen.getByRole('dialog', { name: 'Add transaction' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    await user.click(screen.getByRole('button', { name: 'Show all transactions' }))

    await waitFor(() => expect(notesShown()).toEqual(['November lunch']))
    expect(where()).toHaveTextContent(/^\/transactions\?from=&to=$/)
  })

  it('calls a custom range with nothing in it a filter that matches nothing', async () => {
    fakeLedger([OLD()])
    renderPage('/transactions?from=2026-01-01&to=2026-01-31')

    expect(await screen.findByText('No transactions match these filters')).toBeInTheDocument()
  })

  it('rebuilds the bar from the address when the page is reached again by its link', async () => {
    fakeLedger(LEDGER())
    renderPage('/transactions?type=EXPENSE&q=coffee')
    const user = userEvent.setup()
    await waitFor(() => expect(notesShown()).toEqual(['Coffee']))

    await user.click(screen.getByRole('link', { name: 'Transactions link' }))

    await waitFor(() => expect(notesShown()).toHaveLength(4))
    expect(screen.getByLabelText('Type')).toHaveValue('')
    expect(screen.getByLabelText('Search notes')).toHaveValue('')
    expect(where()).toHaveTextContent(/^\/transactions$/)
  })

  it('says why the categories are missing and still filters by everything else', async () => {
    fakeLedger(LEDGER(), [], { 'GET /categories?includeArchived=true': () => jsonResponse(500, errorBody(500, 'Unexpected error')) })
    renderPage()
    const user = userEvent.setup()
    await screen.findByText('Lunch with team')

    expect(await screen.findByText('Categories could not be loaded')).toBeInTheDocument()
    expect(screen.getByLabelText('Category')).toBeDisabled()
    await user.selectOptions(screen.getByLabelText('Type'), 'Income')
    await waitFor(() => expect(notesShown()).toEqual(['December pay']))
  })

  it('keeps the filters after a save and loads the list again with them', async () => {
    const { api } = fakeLedger(LEDGER())
    renderPage('/transactions?type=EXPENSE')
    const user = userEvent.setup()
    await waitFor(() => expect(notesShown()).toHaveLength(3))

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = await screen.findByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Transport' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '8000')
    fireEvent.change(within(dialog).getByLabelText('Date'), { target: { value: '2026-12-21' } })
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Transport')
    await user.type(within(dialog).getByLabelText('Note (optional)'), 'Angkot')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Angkot', { selector: 'td' })).toBeInTheDocument()
    expect(listRequests(api).at(-1)).toContain('type=EXPENSE')
    expect(screen.getByLabelText('Type')).toHaveValue('EXPENSE')
  })
})
