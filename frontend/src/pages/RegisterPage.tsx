import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { register } from '../api/auth'
import { ApiRequestError } from '../api/client'
import { validate, type Errors, type Field } from './registerValidation'

const FIELDS: Field[] = ['email', 'displayName', 'password']

export default function RegisterPage() {
  const navigate = useNavigate()
  const [values, setValues] = useState<Record<Field, string>>({ email: '', displayName: '', password: '' })
  const [errors, setErrors] = useState<Errors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  function update(field: Field, value: string) {
    setValues((current) => ({ ...current, [field]: value }))
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    setFormError(null)

    const found = validate(values)
    setErrors(found)
    if (Object.keys(found).length > 0) return

    setSubmitting(true)
    try {
      await register({
        email: values.email.trim(),
        displayName: values.displayName.trim(),
        password: values.password,
      })
      navigate('/login', { state: { registered: true } })
    } catch (error) {
      if (error instanceof ApiRequestError && error.status === 409) {
        setErrors({ email: error.message })
      } else if (error instanceof ApiRequestError && error.fieldErrors.length > 0) {
        const fromServer: Errors = {}
        for (const { field, message } of error.fieldErrors) {
          if ((FIELDS as string[]).includes(field)) fromServer[field as Field] = message
        }
        setErrors(fromServer)
      } else {
        setFormError(error instanceof Error ? error.message : 'Something went wrong. Please try again.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="auth-card">
      <img className="auth-logo" src="/favicon.svg" alt="" width="56" height="56" />
      <h1>Create your account</h1>
      <form onSubmit={onSubmit} noValidate>
        <Row label="Email" id="email" error={errors.email}>
          <input
            id="email"
            type="email"
            autoComplete="email"
            value={values.email}
            onChange={(e) => update('email', e.target.value)}
            aria-invalid={errors.email ? true : undefined}
            aria-describedby={errors.email ? 'email-error' : undefined}
          />
        </Row>
        <Row label="Name" id="displayName" error={errors.displayName}>
          <input
            id="displayName"
            type="text"
            autoComplete="name"
            value={values.displayName}
            onChange={(e) => update('displayName', e.target.value)}
            aria-invalid={errors.displayName ? true : undefined}
            aria-describedby={errors.displayName ? 'displayName-error' : undefined}
          />
        </Row>
        <Row label="Password" id="password" error={errors.password} hint="At least 8 characters">
          <input
            id="password"
            type="password"
            autoComplete="new-password"
            value={values.password}
            onChange={(e) => update('password', e.target.value)}
            aria-invalid={errors.password ? true : undefined}
            aria-describedby={errors.password ? 'password-error' : undefined}
          />
        </Row>
        {formError && (
          <p role="alert" className="form-error">
            {formError}
          </p>
        )}
        <button type="submit" disabled={submitting}>
          {submitting ? 'Creating account…' : 'Create account'}
        </button>
      </form>
      <p className="auth-switch">
        Already have an account? <Link to="/login">Log in</Link>
      </p>
    </main>
  )
}

function Row(props: { label: string; id: string; error?: string; hint?: string; children: React.ReactNode }) {
  return (
    <div className="field">
      <label htmlFor={props.id}>{props.label}</label>
      {props.children}
      {props.hint && !props.error && <small className="hint">{props.hint}</small>}
      {props.error && (
        <small id={`${props.id}-error`} className="field-error" role="alert">
          {props.error}
        </small>
      )}
    </div>
  )
}
