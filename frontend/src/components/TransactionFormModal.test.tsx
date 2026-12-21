import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { todayLocal } from '../format/date'
import { errorBody, jsonResponse, stubApi } from '../test/helpers'
import { CATEGORIES, fakeLedger, makeTransaction, sentBodies } from '../test/fakeLedger'
import TransactionFormModal from './TransactionFormModal'

afterEach(() => {
  vi.unstubAllGlobals()
})

async function openForm(ledger = fakeLedger()) {
  const onClose = vi.fn()
  const onSaved = vi.fn()
  render(<TransactionFormModal onClose={onClose} onSaved={onSaved} />)
  const dialog = screen.getByRole('dialog', { name: 'Add transaction' })
  // The Save button stays off until the categories have arrived.
  await within(dialog).findByRole('option', { name: 'Food and drink' })
  return { ...ledger, onClose, onSaved, dialog, user: userEvent.setup() }
}

function optionNames(): string[] {
  return within(screen.getByLabelText('Category')).getAllByRole('option').map((o) => o.textContent ?? '')
}

describe('TransactionFormModal', () => {
  it('opens on Expense with today as the date, the amount focused, and only active expense categories to pick', async () => {
    await openForm()

    expect(screen.getByRole('radio', { name: 'Expense' })).toBeChecked()
    expect(screen.getByLabelText('Date')).toHaveValue(todayLocal())
    expect(screen.getByLabelText('Amount (IDR)')).toHaveFocus()
    expect(optionNames()).toEqual(['Choose a category', 'Food and drink', 'Transport'])
  })

  it('swaps the category list when the type changes and forgets a category of the other type', async () => {
    const { api, user } = await openForm()
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')

    await user.click(screen.getByRole('radio', { name: 'Income' }))

    expect(optionNames()).toEqual(['Choose a category', 'Salary'])
    expect(screen.getByLabelText('Category')).toHaveValue('')

    // What the screen shows is what would be sent: the old expense category must not slip through.
    await user.type(screen.getByLabelText('Amount (IDR)'), '5000')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Choose a category')
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([])
  })

  it('keeps the chosen category when the type is switched to the one it already has', async () => {
    const { user } = await openForm()
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')

    await user.click(screen.getByRole('radio', { name: 'Expense' }))

    expect(screen.getByLabelText('Category')).toHaveValue('2')
  })

  it('shows what the typed amount means in rupiah, so a slip in the zeros is easy to see', async () => {
    const { user } = await openForm()

    await user.type(screen.getByLabelText('Amount (IDR)'), '1500000')

    expect(screen.getByText('Rp 1.500.000')).toBeInTheDocument()
  })

  it('sends the transaction and hands the saved row to the page', async () => {
    const { api, user, onSaved, onClose } = await openForm()

    await user.type(screen.getByLabelText('Amount (IDR)'), '15000.50')
    fireEvent.change(screen.getByLabelText('Date'), { target: { value: '2026-12-20' } })
    await user.selectOptions(screen.getByLabelText('Category'), 'Food and drink')
    await user.type(screen.getByLabelText('Note (optional)'), '  Lunch at the office  ')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(sentBodies(api, 'POST', '/transactions')).toEqual([
      { categoryId: 1, amount: 15000.5, transactionDate: '2026-12-20', note: 'Lunch at the office' },
    ])
    await vi.waitFor(() => expect(onSaved).toHaveBeenCalledTimes(1))
    expect(onSaved.mock.calls[0][0]).toMatchObject({ amount: 15000.5, categoryName: 'Food and drink', type: 'EXPENSE' })
    expect(onClose).not.toHaveBeenCalled()
  })

  it('saves an income in an income category', async () => {
    const { api, user, onSaved } = await openForm()

    await user.click(screen.getByRole('radio', { name: 'Income' }))
    await user.type(screen.getByLabelText('Amount (IDR)'), '5000000')
    await user.selectOptions(screen.getByLabelText('Category'), 'Salary')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(sentBodies(api, 'POST', '/transactions')).toMatchObject([{ categoryId: 4, amount: 5000000, note: null }])
    await vi.waitFor(() => expect(onSaved).toHaveBeenCalled())
  })

  it('names every missing field and sends nothing', async () => {
    const { api, user, onSaved } = await openForm()

    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(screen.getAllByRole('alert').map((e) => e.textContent)).toEqual(['Enter an amount', 'Choose a category'])
    expect(screen.getByLabelText('Amount (IDR)')).toHaveAttribute('aria-invalid', 'true')
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([])
    expect(onSaved).not.toHaveBeenCalled()
  })

  it('refuses 15.000 instead of quietly saving 15 rupiah', async () => {
    const { api, user } = await openForm()

    await user.type(screen.getByLabelText('Amount (IDR)'), '15.000')
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Use at most 2 decimal places')
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([])
  })

  it('puts the server\'s complaint about the category under the category and keeps what was typed', async () => {
    const { user, onSaved } = await openForm()
    // The category was active in the list the form loaded, but the server says it has just been archived.
    vi.unstubAllGlobals()
    stubApi({
      'GET /categories?includeArchived=true': () => jsonResponse(200, CATEGORIES),
      'POST /transactions': () =>
        jsonResponse(
          400,
          errorBody(400, 'Validation failed', '/api/v1/transactions', [
            { field: 'categoryId', message: 'is archived; choose an active category' },
          ]),
        ),
    })

    await user.type(screen.getByLabelText('Amount (IDR)'), '20000')
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Category is archived; choose an active category')).toBeInTheDocument()
    expect(screen.getByLabelText('Amount (IDR)')).toHaveValue('20000')
    expect(onSaved).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
  })

  it('shows an error that belongs to no field at the top of the form', async () => {
    const { user } = await openForm()
    vi.unstubAllGlobals()
    stubApi({ 'POST /transactions': () => jsonResponse(404, errorBody(404, 'Category not found')) })

    await user.type(screen.getByLabelText('Amount (IDR)'), '20000')
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Category not found')).toBeInTheDocument()
  })

  it('tells the user when the server cannot be reached', async () => {
    const { user } = await openForm()
    vi.unstubAllGlobals()
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')))

    await user.type(screen.getByLabelText('Amount (IDR)'), '20000')
    await user.selectOptions(screen.getByLabelText('Category'), 'Transport')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText(/Cannot reach the server/)).toBeInTheDocument()
  })

  it('closes from Cancel and from Escape without saving', async () => {
    const { user, onClose, api } = await openForm()

    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.keyboard('{Escape}')

    expect(onClose).toHaveBeenCalledTimes(2)
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([])
  })

  it('keeps Tab inside the dialog, wrapping from the last control to the first and back', async () => {
    const { user } = await openForm()
    const save = screen.getByRole('button', { name: 'Save' })

    save.focus()
    await user.tab()
    expect(screen.getByRole('radio', { name: 'Expense' })).toHaveFocus()

    await user.tab({ shift: true })
    expect(save).toHaveFocus()
  })

  it('gives focus back to the button that opened it', async () => {
    fakeLedger()
    function Harness() {
      const [open, setOpen] = useState(false)
      return (
        <>
          <button type="button" onClick={() => setOpen(true)}>
            Open the form
          </button>
          {open && <TransactionFormModal onClose={() => setOpen(false)} onSaved={() => setOpen(false)} />}
        </>
      )
    }
    render(<Harness />)
    const user = userEvent.setup()
    const opener = screen.getByRole('button', { name: 'Open the form' })

    await user.click(opener)
    expect(screen.getByLabelText('Amount (IDR)')).toHaveFocus()
    await user.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
  })

  it('keeps Save off until the categories arrive, and offers a retry when they fail', async () => {
    let calls = 0
    stubApi({
      'GET /categories?includeArchived=true': () => {
        calls += 1
        return calls === 1 ? jsonResponse(500, errorBody(500, 'Unexpected error')) : jsonResponse(200, CATEGORIES)
      },
    })
    render(<TransactionFormModal onClose={() => {}} onSaved={() => {}} />)
    const user = userEvent.setup()

    expect(await screen.findByText('Unexpected error')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()

    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('option', { name: 'Transport' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
  })

  it('says so when there is no active category of the chosen type', async () => {
    const { user } = await openForm(fakeLedger([], [CATEGORIES[0], CATEGORIES[1], CATEGORIES[2]]))

    await user.click(screen.getByRole('radio', { name: 'Income' }))

    expect(screen.getByText(/no active income categories/i)).toBeInTheDocument()
  })

  // ------------------------------------------------------------------------------ edit mode

  async function openEditor(transaction = makeTransaction(5, { amount: 1500.5, note: 'Lunch', transactionDate: '2026-12-20' })) {
    const ledger = fakeLedger([transaction])
    const onClose = vi.fn()
    const onSaved = vi.fn()
    render(<TransactionFormModal transaction={transaction} onClose={onClose} onSaved={onSaved} />)
    const dialog = screen.getByRole('dialog', { name: 'Edit transaction' })
    await vi.waitFor(() => expect(within(dialog).getByLabelText('Category')).toBeEnabled())
    return { ...ledger, onClose, onSaved, dialog, user: userEvent.setup() }
  }

  it('opens an existing transaction with all its values filled in', async () => {
    await openEditor()

    expect(screen.getByRole('radio', { name: 'Expense' })).toBeChecked()
    expect(screen.getByLabelText('Amount (IDR)')).toHaveValue('1500.5')
    expect(screen.getByLabelText('Date')).toHaveValue('2026-12-20')
    expect(screen.getByLabelText('Category')).toHaveValue('1')
    expect(screen.getByLabelText('Note (optional)')).toHaveValue('Lunch')
  })

  it('opens an income on Income with its category chosen', async () => {
    await openEditor(makeTransaction(6, { categoryId: 4, amount: 5000000, note: null }))

    expect(screen.getByRole('radio', { name: 'Income' })).toBeChecked()
    expect(screen.getByLabelText('Category')).toHaveValue('4')
    expect(screen.getByLabelText('Note (optional)')).toHaveValue('')
  })

  it('saves over the same transaction with a PUT carrying every field', async () => {
    const { api, user, onSaved } = await openEditor()

    await user.clear(screen.getByLabelText('Note (optional)'))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(sentBodies(api, 'PUT', '/transactions/5')).toEqual([
      { categoryId: 1, amount: 1500.5, transactionDate: '2026-12-20', note: null },
    ])
    expect(sentBodies(api, 'POST', '/transactions')).toEqual([])
    await vi.waitFor(() => expect(onSaved).toHaveBeenCalledTimes(1))
  })

  it('keeps an archived category on the transaction that has it, and offers no other archived one', async () => {
    const { api, user, onSaved } = await openEditor(makeTransaction(7, { categoryId: 3, categoryName: 'Old hobby', note: 'Kit' }))

    expect(optionNames()).toEqual(['Choose a category', 'Food and drink', 'Transport', 'Old hobby (archived)'])
    expect(screen.getByLabelText('Category')).toHaveValue('3')

    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(sentBodies(api, 'PUT', '/transactions/7')).toMatchObject([{ categoryId: 3 }])
    await vi.waitFor(() => expect(onSaved).toHaveBeenCalled())
  })

  it('shows "Transaction not found" when it was deleted elsewhere in the meantime', async () => {
    const { user, onSaved } = await openEditor()
    vi.unstubAllGlobals()
    stubApi({ 'PUT /transactions/5': () => jsonResponse(404, errorBody(404, 'Transaction not found')) })

    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Transaction not found')).toBeInTheDocument()
    expect(onSaved).not.toHaveBeenCalled()
  })
})
