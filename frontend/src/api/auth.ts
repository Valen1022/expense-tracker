import { apiFetch } from './client'
import type { RegisterRequest, User } from './types'

export function register(request: RegisterRequest): Promise<User> {
  return apiFetch<User>('/auth/register', {
    method: 'POST',
    body: JSON.stringify(request),
  })
}
