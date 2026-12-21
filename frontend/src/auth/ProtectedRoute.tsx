import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from './auth-context'

/** Wraps every page except login and register. No valid session means the login page. */
export default function ProtectedRoute() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return (
      <p role="status" className="page-status">
        Loading…
      </p>
    )
  }
  if (status === 'anonymous') {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  }
  return <Outlet />
}
