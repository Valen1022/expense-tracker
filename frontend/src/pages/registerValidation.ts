export type Field = 'email' | 'displayName' | 'password'
export type Errors = Partial<Record<Field, string>>

/** Same rules as the server, so most mistakes are caught before a request is sent. */
export function validate(values: Record<Field, string>): Errors {
  const errors: Errors = {}
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email.trim())) {
    errors.email = 'Enter a valid email address'
  }
  if (values.displayName.trim() === '') {
    errors.displayName = 'Enter your name'
  } else if (values.displayName.trim().length > 100) {
    errors.displayName = 'Use at most 100 characters'
  }
  if (values.password.length < 8) {
    errors.password = 'Use at least 8 characters'
  }
  return errors
}
