import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import { errorBody, fakeJwt, jsonResponse, stubApi } from '../test/helpers'
import AuthProvider from './AuthProvider'
import { readToken, saveToken } from './tokenStorage'

const RANI = { id: 7, email: 'rani@example.com', displayName: 'Rani' }

function renderApp(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  )
}

async function logInAs(email: string, password: string) {
  const user = userEvent.setup()
  // user.type refuses an empty string, and an empty field is exactly what some tests need.
  if (email !== '') await user.type(screen.getByLabelText('Email'), email)
  if (password !== '') await user.type(screen.getByLabelText('Password'), password)
  await user.click(screen.getByRole('button', { name: 'Log in' }))
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('protected pages', () => {
  it('sends a visitor without a token to the login page and calls no API', () => {
    const api = stubApi({})
    renderApp('/')

    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(api).not.toHaveBeenCalled()
  })

  it('drops an expired token, says why, and calls no API', () => {
    saveToken(fakeJwt(-60))
    const api = stubApi({})
    renderApp('/')

    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Your session has ended')
    expect(readToken()).toBeNull()
    expect(api).not.toHaveBeenCalled()
  })

  it('keeps the user signed in after a reload by asking the server who the token belongs to', async () => {
    const token = fakeJwt(3600)
    saveToken(token)
    const api = stubApi({ 'GET /auth/me': () => jsonResponse(200, RANI) })
    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
    expect(screen.getByText(/Welcome, Rani/)).toBeInTheDocument()
    const [, init] = api.mock.calls[0] as unknown as [string, RequestInit]
    expect(new Headers(init.headers).get('Authorization')).toBe(`Bearer ${token}`)
  })

  it('sends the user to the login page when the server rejects the stored token', async () => {
    saveToken(fakeJwt(3600))
    stubApi({ 'GET /auth/me': () => jsonResponse(401, errorBody(401, 'Authentication is required')) })
    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Your session has ended')
    expect(readToken()).toBeNull()
  })

  it('sends an unknown address to the dashboard, and from there to login when signed out', () => {
    stubApi({})
    renderApp('/somewhere/else')

    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument()
  })
})

describe('log in and out', () => {
  it('logs in, lands on the dashboard for the current month, and logs out again', async () => {
    const token = fakeJwt(28800)
    const api = stubApi({
      'POST /auth/login': () =>
        jsonResponse(200, { accessToken: token, tokenType: 'Bearer', expiresInSeconds: 28800, user: RANI }),
    })
    renderApp('/login')

    await logInAs(' rani@example.com ', '12345678')

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
    const month = new Date().toLocaleDateString('en', { month: 'long', year: 'numeric' })
    expect(screen.getByText(month)).toBeInTheDocument()
    expect(readToken()).toBe(token)
    const [url, init] = api.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/v1/auth/login')
    expect(JSON.parse(init.body as string)).toEqual({ email: 'rani@example.com', password: '12345678' })
    expect(new Headers(init.headers).has('Authorization')).toBe(false)

    await userEvent.setup().click(screen.getByRole('button', { name: 'Log out' }))

    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(readToken()).toBeNull()
    expect(screen.queryByText(/Your session has ended/)).not.toBeInTheDocument()
  })

  it('shows the same message for a wrong password and does not call it an expired session', async () => {
    stubApi({
      'POST /auth/login': () => jsonResponse(401, errorBody(401, 'Email or password is wrong', '/api/v1/auth/login')),
    })
    renderApp('/login')

    await logInAs('rani@example.com', 'wrong-password')

    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is wrong')
    expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(screen.queryByText(/Your session has ended/)).not.toBeInTheDocument()
    expect(readToken()).toBeNull()
    expect(screen.getByRole('button', { name: 'Log in' })).toBeEnabled()
  })

  it('checks both fields in the browser and sends nothing', async () => {
    const api = stubApi({})
    renderApp('/login')

    await logInAs('not-an-email', '')

    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    expect(screen.getByText('Enter your password')).toBeInTheDocument()
    expect(api).not.toHaveBeenCalled()
  })

  it('shows the server message when the server cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('network down')))
    renderApp('/login')

    await logInAs('rani@example.com', '12345678')

    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Cannot reach the server'))
  })

  it('moves a signed-in user away from the login page', async () => {
    saveToken(fakeJwt(3600))
    stubApi({ 'GET /auth/me': () => jsonResponse(200, RANI) })
    renderApp('/login')

    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
  })

  it('ends the session when a later request comes back 401', async () => {
    saveToken(fakeJwt(3600))
    let calls = 0
    stubApi({
      'GET /auth/me': () => {
        calls += 1
        return calls === 1 ? jsonResponse(200, RANI) : jsonResponse(401, errorBody(401, 'Authentication is required'))
      },
    })
    const { unmount } = renderApp('/')
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
    unmount()

    // A second visit with the same stored token: the server now refuses it.
    renderApp('/')
    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(readToken()).toBeNull()
  })
})
