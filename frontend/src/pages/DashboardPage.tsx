import { useState } from 'react'
import { useAuth } from '../auth/auth-context'

function currentMonthLabel(): string {
  return new Date().toLocaleDateString('en', { month: 'long', year: 'numeric' })
}

/** A first version: it greets the user and names the current month. The totals and charts come with US-07 to US-09. */
export default function DashboardPage() {
  const { user } = useAuth()
  const [month] = useState(currentMonthLabel)

  return (
    <>
      <h1>Dashboard</h1>
      <p className="hint">{month}</p>
      <p>Welcome, {user?.displayName}. Your totals and charts will show here.</p>
    </>
  )
}
