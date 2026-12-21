import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthContext, type AuthState } from '../auth/auth-context'
import { fakeLedger, sentBodies } from '../test/fakeLedger'
import DashboardPage from './DashboardPage'

const SIGNED_IN: AuthState = {
  status: 'authenticated',
  user: { id: 7, email: 'rani@example.com', displayName: 'Rani' },
  sessionExpired: false,
  login: async () => {},
  logout: () => {},
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('DashboardPage', () => {
  it('greets the user and adds a transaction from the dialog', async () => {
    const { api } = fakeLedger()
    render(
      <AuthContext.Provider value={SIGNED_IN}>
        <DashboardPage />
      </AuthContext.Provider>,
    )
    const user = userEvent.setup()
    expect(screen.getByText(/Welcome, Rani/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add transaction' }))
    const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
    await within(dialog).findByRole('option', { name: 'Food and drink' })
    await user.type(within(dialog).getByLabelText('Amount (IDR)'), '32000')
    await user.selectOptions(within(dialog).getByLabelText('Category'), 'Food and drink')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Transaction saved.')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(sentBodies(api, 'POST', '/transactions')).toMatchObject([{ categoryId: 1, amount: 32000 }])
  })
})
