import { apiFetch } from './client'
import type { Category, CategoryType, CreateCategoryRequest, UpdateCategoryRequest } from './types'

export interface ListOptions {
  type?: CategoryType
  includeArchived?: boolean
}

/** Active categories unless includeArchived is true. The add-transaction form uses the default. */
export function listCategories(options: ListOptions = {}): Promise<Category[]> {
  const params = new URLSearchParams()
  if (options.type) params.set('type', options.type)
  if (options.includeArchived) params.set('includeArchived', 'true')
  const query = params.toString()
  return apiFetch<Category[]>(`/categories${query ? `?${query}` : ''}`)
}

export function createCategory(request: CreateCategoryRequest): Promise<Category> {
  return apiFetch<Category>('/categories', { method: 'POST', body: JSON.stringify(request) })
}

export function updateCategory(id: number, patch: UpdateCategoryRequest): Promise<Category> {
  return apiFetch<Category>(`/categories/${id}`, { method: 'PATCH', body: JSON.stringify(patch) })
}
