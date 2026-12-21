import { apiFetch } from './client'
import type { LoginRequest, LoginResponse, RegisterRequest, User } from './types'

export function register(request: RegisterRequest): Promise<User> {
  return apiFetch<User>('/auth/register', {
    method: 'POST',
    body: JSON.stringify(request),
  })
}

export function login(request: LoginRequest): Promise<LoginResponse> {
  return apiFetch<LoginResponse>('/auth/login', {
    method: 'POST',
    body: JSON.stringify(request),
  })
}

export function fetchMe(): Promise<User> {
  return apiFetch<User>('/auth/me')
}
