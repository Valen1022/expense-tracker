import { Link, useLocation } from 'react-router-dom'

/** Placeholder until US-02 adds the real form. It only shows the notice after a successful sign-up. */
export default function LoginPage() {
  const location = useLocation()
  const registered = (location.state as { registered?: boolean } | null)?.registered === true

  return (
    <main className="auth-card">
      <h1>Log in</h1>
      {registered && (
        <p role="status" className="notice">
          Account created. Log in to continue.
        </p>
      )}
      <p className="hint">The login form arrives with story US-02.</p>
      <p className="auth-switch">
        No account yet? <Link to="/register">Create one</Link>
      </p>
    </main>
  )
}
