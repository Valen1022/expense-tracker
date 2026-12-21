import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AuthProvider from '../auth/AuthProvider'
import LoginPage from './LoginPage'
import RegisterPage from './RegisterPage'
import { validate } from './registerValidation'

function renderRegister() {
  return render(
    <MemoryRouter initialEntries={['/register']}>
      <AuthProvider>
        <Routes>
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/login" element={<LoginPage />} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

function mockFetch(status: number, body: unknown) {
  const fn = vi.fn().mockResolvedValue(
    new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }),
  )
  vi.stubGlobal('fetch', fn)
  return fn
}

async function fillAndSubmit(email: string, name: string, password: string) {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Email'), email)
  await user.type(screen.getByLabelText('Name'), name)
  await user.type(screen.getByLabelText('Password'), password)
  await user.click(screen.getByRole('button', { name: 'Create account' }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('validate', () => {
  it('accepts good values', () => {
    expect(validate({ email: 'rani@example.com', displayName: 'Rani', password: '12345678' })).toEqual({})
  })

  it('flags each bad field on its own', () => {
    expect(validate({ email: 'nope', displayName: ' ', password: '1234567' })).toEqual({
      email: 'Enter a valid email address',
      displayName: 'Enter your name',
      password: 'Use at least 8 characters',
    })
  })
})

describe('RegisterPage', () => {
  it('shows a field error and sends nothing when the password is too short', async () => {
    const fetchMock = mockFetch(201, {})
    renderRegister()

    await fillAndSubmit('rani@example.com', 'Rani', '1234567')

    expect(await screen.findByText('Use at least 8 characters')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('sends the form and moves to the login page after a 201', async () => {
    const fetchMock = mockFetch(201, { id: 1, email: 'rani@example.com', displayName: 'Rani' })
    renderRegister()

    await fillAndSubmit('rani@example.com', 'Rani', '12345678')

    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Account created')
    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('/api/v1/auth/register')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body as string)).toEqual({
      email: 'rani@example.com',
      displayName: 'Rani',
      password: '12345678',
    })
  })

  it('shows the duplicate-email message under the email field after a 409', async () => {
    mockFetch(409, {
      timestamp: '2026-12-21T08:00:00.000Z',
      status: 409,
      error: 'Conflict',
      message: 'This email is already registered',
      path: '/api/v1/auth/register',
      fieldErrors: [],
    })
    renderRegister()

    await fillAndSubmit('rani@example.com', 'Rani', '12345678')

    expect(await screen.findByText('This email is already registered')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Create your account' })).toBeInTheDocument()
  })

  it('maps field errors from a 400 onto their fields', async () => {
    mockFetch(400, {
      timestamp: '2026-12-21T08:00:00.000Z',
      status: 400,
      error: 'Bad Request',
      message: 'Validation failed',
      path: '/api/v1/auth/register',
      fieldErrors: [{ field: 'password', message: 'must be at most 72 bytes' }],
    })
    renderRegister()

    await fillAndSubmit('rani@example.com', 'Rani', '12345678')

    expect(await screen.findByText('must be at most 72 bytes')).toBeInTheDocument()
  })

  it('shows one message when the server cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('network down')))
    renderRegister()

    await fillAndSubmit('rani@example.com', 'Rani', '12345678')

    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Cannot reach the server'))
  })
})
