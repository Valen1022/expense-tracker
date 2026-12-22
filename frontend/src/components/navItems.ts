import type { IconName } from './Icon'

export interface NavItem {
  to: string
  label: string
  icon: IconName
}

/** The top bar on wide screens and the bottom tab bar on narrow ones. Each story adds its own entry. */
export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Dashboard', icon: 'home' },
  { to: '/transactions', label: 'Transactions', icon: 'list' },
  { to: '/categories', label: 'Categories', icon: 'tag' },
  { to: '/budgets', label: 'Budgets', icon: 'gauge' },
]
