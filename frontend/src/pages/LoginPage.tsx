import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { ApiRequestError } from '../api/client'
import { useAuth } from '../auth/auth-context'

type Field = 'email' | 'password'
type Errors = Partial<Record<Field, string>>

function validate(email: string, password: string): Errors {
  const errors: Errors = {}
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) errors.email = 'Enter a valid email address'
  if (password === '') errors.password = 'Enter your password'
  return errors
}

/** Only follow an in-app path, never an address that someone put into the state. */
function safeTarget(from: unknown): string {
  return typeof from === 'string' && from.startsWith('/') && !from.startsWith('//') ? from : '/'
}

export default function LoginPage() {
  const { status, login, sessionExpired } = useAuth()
  const location = useLocation()
  const state = location.state as { registered?: boolean; from?: string } | null

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  if (status === 'authenticated') {
    return <Navigate to={safeTarget(state?.from)} replace />
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)

    const found = validate(email, password)
    setErrors(found)
    if (Object.keys(found).length > 0) return

    setSubmitting(true)
    try {
      await login(email.trim(), password)
      // The page redirects by itself once the session is authenticated.
    } catch (error) {
      if (error instanceof ApiRequestError && error.status === 400 && error.fieldErrors.length > 0) {
        const fromServer: Errors = {}
        for (const { field, message } of error.fieldErrors) {
          if (field === 'email' || field === 'password') fromServer[field] = message
        }
        setErrors(fromServer)
      } else {
        setFormError(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      }
      setSubmitting(false)
    }
  }

  return (
    <main className="auth-card">
      <img className="auth-logo" src="/favicon.svg" alt="" width="56" height="56" />
      <h1>Log in</h1>
      {state?.registered === true && (
        <p role="status" className="notice">
          Account created. Log in to continue.
        </p>
      )}
      {sessionExpired && (
        <p role="status" className="notice notice-warn">
          Your session has ended. Log in again to continue.
        </p>
      )}
      <form onSubmit={onSubmit} noValidate>
        <div className="field">
          <label htmlFor="email">Email</label>
          <input
            id="email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            aria-invalid={errors.email ? true : undefined}
            aria-describedby={errors.email ? 'email-error' : undefined}
          />
          {errors.email && (
            <small id="email-error" className="field-error" role="alert">
              {errors.email}
            </small>
          )}
        </div>
        <div className="field">
          <label htmlFor="password">Password</label>
          <input
            id="password"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            aria-invalid={errors.password ? true : undefined}
            aria-describedby={errors.password ? 'password-error' : undefined}
          />
          {errors.password && (
            <small id="password-error" className="field-error" role="alert">
              {errors.password}
            </small>
          )}
        </div>
        {formError && (
          <p role="alert" className="form-error banner-error">
            {formError}
          </p>
        )}
        <button type="submit" disabled={submitting}>
          {submitting ? 'Logging in…' : 'Log in'}
        </button>
      </form>
      <p className="auth-switch">
        No account yet? <Link to="/register">Create one</Link>
      </p>
    </main>
  )
}
