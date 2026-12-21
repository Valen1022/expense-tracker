import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { Category, CategoryType } from '../api/types'
import { errorBody, jsonResponse, stubApi } from '../test/helpers'
import CategoriesPage from './CategoriesPage'

const SEED: Category[] = [
  { id: 1, name: 'Food and drink', type: 'EXPENSE', archived: false },
  { id: 2, name: 'Transport', type: 'EXPENSE', archived: false },
  { id: 3, name: 'Old hobby', type: 'EXPENSE', archived: true },
  { id: 4, name: 'Salary', type: 'INCOME', archived: false },
]

/** A tiny stand-in for the API: the same rules as the real one, kept in memory. */
function fakeApi(initial: Category[] = SEED) {
  const data = initial.map((c) => ({ ...c }))
  let nextId = 100
  const duplicate = (name: string, type: CategoryType, exceptId?: number) =>
    data.some((c) => c.type === type && c.id !== exceptId && c.name.toLowerCase() === name.toLowerCase())
  const taken = () => jsonResponse(409, errorBody(409, 'This category already exists'))

  const routes: Parameters<typeof stubApi>[0] = {
    'GET /categories?includeArchived=true': () => jsonResponse(200, data),
    'POST /categories': ({ json }) => {
      const body = json as { name: string; type: CategoryType }
      if (duplicate(body.name, body.type)) return taken()
      const created: Category = { id: nextId++, name: body.name, type: body.type, archived: false }
      data.push(created)
      return jsonResponse(201, created)
    },
  }
  for (const { id } of initial) {
    routes[`PATCH /categories/${id}`] = ({ json }) => {
      const patch = json as { name?: string; archived?: boolean }
      const target = data.find((c) => c.id === id)!
      if (patch.name !== undefined && duplicate(patch.name, target.type, id)) return taken()
      if (patch.name !== undefined) target.name = patch.name
      if (patch.archived !== undefined) target.archived = patch.archived
      return jsonResponse(200, target)
    }
  }
  return { api: stubApi(routes), data }
}

function section(title: string) {
  return within(screen.getByRole('region', { name: title }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('CategoriesPage', () => {
  it('lists expense and income categories in their own sections and hides archived ones', async () => {
    fakeApi()
    render(<CategoriesPage />)

    expect(await screen.findByRole('heading', { name: 'Categories' })).toBeInTheDocument()
    expect(section('Expense').getByText('Food and drink')).toBeInTheDocument()
    expect(section('Expense').getByText('Transport')).toBeInTheDocument()
    expect(section('Income').getByText('Salary')).toBeInTheDocument()
    expect(screen.queryByText('Old hobby')).not.toBeInTheDocument()
    expect(section('Expense').queryByText('Salary')).not.toBeInTheDocument()
  })

  it('shows archived categories with a Restore button when asked', async () => {
    fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')

    await userEvent.setup().click(screen.getByRole('checkbox', { name: 'Show archived' }))

    expect(section('Expense').getByText('Old hobby')).toBeInTheDocument()
    expect(section('Expense').getByText('Archived')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Restore Old hobby' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Archive Food and drink' })).toBeInTheDocument()
  })

  it('adds a category to the list of its type and clears the field', async () => {
    const { api } = fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), '  Freelance ')
    await user.selectOptions(screen.getByLabelText('Type'), 'INCOME')
    await user.click(screen.getByRole('button', { name: 'Add category' }))

    expect(await section('Income').findByText('Freelance')).toBeInTheDocument()
    expect(screen.getByLabelText('Name')).toHaveValue('')
    const post = api.mock.calls.find(([, init]) => (init as RequestInit | undefined)?.method === 'POST')!
    expect(JSON.parse((post[1] as RequestInit).body as string)).toEqual({ name: 'Freelance', type: 'INCOME' })
  })

  it('shows "This category already exists" under the name field and adds nothing', async () => {
    fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), 'FOOD AND DRINK')
    await user.click(screen.getByRole('button', { name: 'Add category' }))

    expect(await screen.findByText('This category already exists')).toBeInTheDocument()
    expect(section('Expense').getAllByRole('listitem')).toHaveLength(2)
    expect(screen.getByLabelText('Name')).toHaveValue('FOOD AND DRINK')
  })

  it('checks the name in the browser and sends nothing', async () => {
    const { api } = fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Add category' }))
    expect(await screen.findByText('Enter a name')).toBeInTheDocument()

    await user.click(screen.getByLabelText('Name'))
    await user.paste('x'.repeat(61))
    await user.click(screen.getByRole('button', { name: 'Add category' }))
    expect(await screen.findByText('Use at most 60 characters')).toBeInTheDocument()

    const posts = api.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'POST')
    expect(posts).toHaveLength(0)
  })

  it('renames a category and shows the new name', async () => {
    const { api } = fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Rename Food and drink' }))
    const input = screen.getByLabelText('New name for Food and drink')
    expect(input).toHaveValue('Food and drink')
    await user.clear(input)
    await user.type(input, ' Groceries ')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await section('Expense').findByText('Groceries')).toBeInTheDocument()
    expect(screen.queryByText('Food and drink')).not.toBeInTheDocument()
    const patch = api.mock.calls.find(([url]) => String(url).endsWith('/categories/1'))!
    expect(JSON.parse((patch[1] as RequestInit).body as string)).toEqual({ name: 'Groceries' })
  })

  it('keeps the editor open and shows the message when the new name is already taken', async () => {
    fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Rename Food and drink' }))
    const input = screen.getByLabelText('New name for Food and drink')
    await user.clear(input)
    await user.type(input, 'transport')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('This category already exists')).toBeInTheDocument()
    expect(screen.getByLabelText('New name for Food and drink')).toBeInTheDocument()
  })

  it('leaves the name alone when the rename is cancelled', async () => {
    const { api } = fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Rename Food and drink' }))
    await user.type(screen.getByLabelText('New name for Food and drink'), ' and more')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByText('Food and drink')).toBeInTheDocument()
    const patches = api.mock.calls.filter(([, init]) => (init as RequestInit | undefined)?.method === 'PATCH')
    expect(patches).toHaveLength(0)
  })

  it('archives a category out of the list and restores it from the archived view', async () => {
    const { api } = fakeApi()
    render(<CategoriesPage />)
    await screen.findByText('Food and drink')
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Archive Food and drink' }))
    await waitFor(() => expect(screen.queryByText('Food and drink')).not.toBeInTheDocument())
    const patch = api.mock.calls.find(([url]) => String(url).endsWith('/categories/1'))!
    expect(JSON.parse((patch[1] as RequestInit).body as string)).toEqual({ archived: true })

    await user.click(screen.getByRole('checkbox', { name: 'Show archived' }))
    await user.click(screen.getByRole('button', { name: 'Restore Food and drink' }))
    await waitFor(() => expect(screen.getByRole('button', { name: 'Archive Food and drink' })).toBeInTheDocument())
    expect(screen.queryByRole('button', { name: 'Restore Food and drink' })).not.toBeInTheDocument()
  })

  it('shows an empty message for a type with nothing to show', async () => {
    fakeApi([{ id: 1, name: 'Food and drink', type: 'EXPENSE', archived: false }])
    render(<CategoriesPage />)

    expect(await screen.findByText('No income categories to show.')).toBeInTheDocument()
  })

  it('offers Try again when the list cannot be loaded', async () => {
    let calls = 0
    stubApi({
      'GET /categories?includeArchived=true': () => {
        calls += 1
        return calls === 1 ? jsonResponse(500, errorBody(500, 'Unexpected error')) : jsonResponse(200, SEED)
      },
    })
    render(<CategoriesPage />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Unexpected error')
    await userEvent.setup().click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Food and drink')).toBeInTheDocument()
  })
})
