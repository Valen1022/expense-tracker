import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/auth-context'
import Icon from './Icon'
import { NAV_ITEMS } from './navItems'

/** The frame shared by every signed-in page: top bar (bottom tabs under 600 px) and the page body. */
export default function AppLayout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  function onLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="app-shell">
      <header className="topbar">
        <span className="brand">
          <img src="/favicon.svg" alt="" width="30" height="30" />
          Expense Tracker
        </span>
        <nav aria-label="Main" className="mainnav">
          {NAV_ITEMS.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.to === '/'}>
              <Icon name={item.icon} />
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="topbar-user">
          <span className="user-name">{user?.displayName}</span>
          <button type="button" className="btn-small btn-secondary" onClick={onLogout}>
            Log out
          </button>
        </div>
      </header>
      <main className="page">
        <Outlet />
      </main>
    </div>
  )
}
