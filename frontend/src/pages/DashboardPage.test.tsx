import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { MonthlySummary } from '../api/types'
import { AuthContext, type AuthState } from '../auth/auth-context'
import { errorBody, jsonResponse } from '../test/helpers'
import { fakeLedger, sentBodies } from '../test/fakeLedger'
import DashboardPage from './DashboardPage'

const SIGNED_IN: AuthState = {
  status: 'authenticated',
  user: { id: 7, email: 'rani@example.com', displayName: 'Rani' },
  sessionExpired: false,
  login: async () => {},
  logout: () => {},
}

function Where() {
  const { pathname, search } = useLocation()
  return <p data-testid="where">{pathname + search}</p>
}

function renderPage(path = '/') {
  return render(
    <AuthContext.Provider value={SIGNED_IN}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/" element={<DashboardPage />} />
        </Routes>
        <Where />
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

function summary(overrides: Partial<MonthlySummary> = {}): MonthlySummary {
  return { totalIncome: 0, totalExpense: 0, balance: 0, byCategory: [], daily: [], ...overrides }
}

const DECEMBER = summary({
  totalIncome: 8500000,
  totalExpense: 3120000,
  balance: 5380000,
  byCategory: [{ categoryId: 1, name: 'Food and drink', amount: 3120000, percent: 100 }],
})
const NOVEMBER = summary({ totalIncome: 1000000, totalExpense: 250000.5, balance: 749999.5 })

/** One answer per month; a month that is not listed is an empty one. */
function months(answers: Record<string, MonthlySummary>) {
  return {
    'GET /summary/monthly?*': ({ url }: { url: string }) =>
      jsonResponse(200, answers[new URL(url, 'http://localhost').searchParams.get('month') ?? ''] ?? summary()),
  }
}

function summaryRequests(api: ReturnType<typeof fakeLedger>['api']): string[] {
  return api.mock.calls
    .map(([url]) => String(url).replace(/^.*\/api\/v1/, ''))
    .filter((url) => url.startsWith('/summary/'))
}

function card(name: string): HTMLElement {
  const term = screen.getByText(name, { selector: 'dt' })
  return term.parentElement as HTMLElement
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 11, 21, 12, 0, 0))
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('DashboardPage', () => {
  it('greets the user and shows the three cards of the current month', async () => {
    const { api } = fakeLedger([], undefined, months({ '2026-12': DECEMBER }))
    renderPage()

    expect(screen.getByText(/Welcome, Rani/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'December 2026' })).toBeInTheDocument()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))

    expect(card('Expense')).toHaveTextContent('Rp 3.120.000')
    expect(card('Balance')).toHaveTextContent('Rp 5.380.000')
    expect(screen.getByRole('region', { name: 'Summary for December 2026' })).toBeInTheDocument()
    expect(summaryRequests(api)).toEqual(['/summary/monthly?month=2026-12'])
  })

  it('shows a minus on the balance when more went out than came in', async () => {
    fakeLedger([], undefined, months({ '2026-12': summary({ totalIncome: 100, totalExpense: 250000, balance: -249900 }) }))
    renderPage()

    await waitFor(() => expect(card('Balance')).toHaveTextContent(/^Balance-Rp\s249\.900$/))
  })

  it('goes to the month before and after, keeps it in the address and asks for that month', async () => {
    const { api } = fakeLedger([], undefined, months({ '2026-12': DECEMBER, '2026-11': NOVEMBER, '2027-01': summary({ totalIncome: 5 }) }))
    renderPage()
    const user = userEvent.setup()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))
    expect(screen.queryByRole('button', { name: 'This month' })).not.toBeInTheDocument()
    expect(screen.getByTestId('where')).toHaveTextContent(/^\/$/)

    await user.click(screen.getByRole('button', { name: 'Previous month' }))

    expect(screen.getByRole('heading', { name: 'November 2026' })).toBeInTheDocument()
    await waitFor(() => expect(card('Expense')).toHaveTextContent('Rp 250.000,50'))
    expect(card('Income')).toHaveTextContent('Rp 1.000.000')
    expect(screen.getByTestId('where')).toHaveTextContent('/?month=2026-11')

    await user.click(screen.getByRole('button', { name: 'This month' }))
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))
    expect(screen.getByTestId('where')).toHaveTextContent(/^\/$/)

    await user.click(screen.getByRole('button', { name: 'Next month' }))
    expect(screen.getByRole('heading', { name: 'January 2027' })).toBeInTheDocument()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 5'))
    expect(summaryRequests(api)).toEqual([
      '/summary/monthly?month=2026-12',
      '/summary/monthly?month=2026-11',
      '/summary/monthly?month=2026-12',
      '/summary/monthly?month=2027-01',
    ])
  })

  it('opens on the month in the address', async () => {
    const { api } = fakeLedger([], undefined, months({ '2026-11': NOVEMBER }))
    renderPage('/?month=2026-11')

    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 1.000.000'))
    expect(screen.getByRole('heading', { name: 'November 2026' })).toBeInTheDocument()
    expect(summaryRequests(api)).toEqual(['/summary/monthly?month=2026-11'])
  })

  it('ignores a month in the address that is no month the server knows', async () => {
    for (const bad of ['2026-13', '1999-12', '2100-01', 'abc', '']) {
      const { api } = fakeLedger([], undefined, months({ '2026-12': DECEMBER }))
      const view = renderPage(`/?month=${bad}`)

      await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))
      expect(summaryRequests(api)).toEqual(['/summary/monthly?month=2026-12'])
      view.unmount()
      vi.unstubAllGlobals()
    }
  })

  it('stops at the first and the last month the server knows', async () => {
    fakeLedger([], undefined, months({}))
    const first = renderPage('/?month=2000-01')
    expect(screen.getByRole('button', { name: 'Previous month' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Next month' })).toBeEnabled()
    first.unmount()

    renderPage('/?month=2099-12')
    expect(screen.getByRole('button', { name: 'Next month' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Previous month' })).toBeEnabled()
  })

  it('says a month without transactions is empty and offers to add one', async () => {
    fakeLedger([], undefined, months({}))
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByText('No transactions in December 2026 yet.')).toBeInTheDocument()
    expect(card('Income')).toHaveTextContent('Rp 0')
    expect(card('Balance')).toHaveTextContent('Rp 0')
    expect(screen.queryByRole('link', { name: /See transactions/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add a transaction' }))
    expect(screen.getByRole('dialog', { name: 'Add transaction' })).toBeInTheDocument()
  })

  it('links a month with transactions to its transactions, and this month to the plain list', async () => {
    fakeLedger([], undefined, months({ '2026-12': DECEMBER, '2026-11': NOVEMBER }))
    renderPage()
    const user = userEvent.setup()

    const december = await screen.findByRole('link', { name: 'See transactions of December 2026' })
    expect(december).toHaveAttribute('href', '/transactions')

    await user.click(screen.getByRole('button', { name: 'Previous month' }))
    const november = await screen.findByRole('link', { name: 'See transactions of November 2026' })
    expect(november).toHaveAttribute('href', '/transactions?from=2026-11-01&to=2026-11-30')
  })

  it('adds a transaction from the dialog and loads the month again', async () => {
    let calls = 0
    const { api } = fakeLedger([], undefined, {
      'GET /summary/monthly?*': () => {
        calls += 1
        return jsonResponse(200, calls === 1 ? summary() : summary({ totalExpense: 32000, balance: -32000 }))
      },
    })
    renderPage()
    const user = userEvent.setup()
    expect(await screen.findByText('No transactions in December 2026 yet.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Food and drink' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '32000')
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Food and drink')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Transaction saved.')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentBodies(api, 'POST', '/transactions')).toMatchObject([{ categoryId: 1, amount: 32000 }])
    await waitFor(() => expect(card('Expense')).toHaveTextContent('Rp 32.000'))
    expect(card('Balance')).toHaveTextContent('-Rp 32.000')
    expect(screen.queryByText('No transactions in December 2026 yet.')).not.toBeInTheDocument()
    expect(summaryRequests(api)).toHaveLength(2)
  })

  it('keeps the old numbers of the same month on screen while it loads again after a save', async () => {
    let release: (response: Response) => void = () => {}
    let calls = 0
    fakeLedger([], undefined, {
      'GET /summary/monthly?*': () => {
        calls += 1
        if (calls === 1) return jsonResponse(200, DECEMBER)
        return new Promise<Response>((resolve) => {
          release = resolve
        }) as unknown as Response
      },
    })
    renderPage()
    const user = userEvent.setup()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Food and drink' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '1000')
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Food and drink')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    await screen.findByText('Transaction saved.')

    expect(card('Income')).toHaveTextContent('Rp 8.500.000')
    release(jsonResponse(200, summary({ totalIncome: 9000000, balance: 9000000 })))
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 9.000.000'))
  })

  it('never shows the numbers of one month under another month', async () => {
    let release: (response: Response) => void = () => {}
    fakeLedger([], undefined, {
      'GET /summary/monthly?*': ({ url }) => {
        if (url.includes('2026-11')) {
          return new Promise<Response>((resolve) => {
            release = resolve
          }) as unknown as Response
        }
        return jsonResponse(200, DECEMBER)
      },
    })
    renderPage()
    const user = userEvent.setup()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))

    await user.click(screen.getByRole('button', { name: 'Previous month' }))

    expect(screen.getByRole('heading', { name: 'November 2026' })).toBeInTheDocument()
    expect(screen.queryByText('Income', { selector: 'dt' })).not.toBeInTheDocument()
    expect(screen.queryByText(/Rp 8\.500\.000/)).not.toBeInTheDocument()
    expect(screen.getByText('Loading…')).toBeInTheDocument()

    release(jsonResponse(200, NOVEMBER))
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 1.000.000'))
  })

  it('ignores a late answer for a month the user already left', async () => {
    const waiting: Record<string, (response: Response) => void> = {}
    fakeLedger([], undefined, {
      'GET /summary/monthly?*': ({ url }) =>
        new Promise<Response>((resolve) => {
          waiting[new URL(url, 'http://localhost').searchParams.get('month') ?? ''] = resolve
        }) as unknown as Response,
    })
    renderPage()
    const user = userEvent.setup()
    await waitFor(() => expect(waiting['2026-12']).toBeDefined())

    await user.click(screen.getByRole('button', { name: 'Previous month' }))
    await waitFor(() => expect(waiting['2026-11']).toBeDefined())
    waiting['2026-11'](jsonResponse(200, NOVEMBER))
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 1.000.000'))

    waiting['2026-12'](jsonResponse(200, DECEMBER))
    await new Promise((resolve) => setTimeout(resolve, 20))

    expect(screen.getByRole('heading', { name: 'November 2026' })).toBeInTheDocument()
    expect(card('Income')).toHaveTextContent('Rp 1.000.000')
    expect(screen.queryByText(/Rp 8\.500\.000/)).not.toBeInTheDocument()
  })

  it('shows a failed load with a retry that works', async () => {
    let calls = 0
    fakeLedger([], undefined, {
      'GET /summary/monthly?*': () => {
        calls += 1
        return calls === 1 ? jsonResponse(500, errorBody(500, 'Unexpected error')) : jsonResponse(200, DECEMBER)
      },
    })
    renderPage()
    const user = userEvent.setup()

    expect(await screen.findByRole('alert')).toHaveTextContent('Unexpected error')
    expect(screen.queryByText('Income', { selector: 'dt' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('clears the message about a saved transaction when the month changes', async () => {
    fakeLedger([], undefined, months({ '2026-12': DECEMBER }))
    renderPage()
    const user = userEvent.setup()
    await waitFor(() => expect(card('Income')).toHaveTextContent('Rp 8.500.000'))

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Food and drink' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '1000')
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Food and drink')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    await screen.findByText('Transaction saved.')

    await user.click(screen.getByRole('button', { name: 'Previous month' }))

    expect(screen.queryByText('Transaction saved.')).not.toBeInTheDocument()
  })
})
