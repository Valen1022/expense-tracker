export interface NavItem {
  to: string
  label: string
}

/** The top bar on wide screens and the bottom tab bar on narrow ones. Each story adds its own entry. */
export const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Dashboard' },
  { to: '/categories', label: 'Categories' },
]
