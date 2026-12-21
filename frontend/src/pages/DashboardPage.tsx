import { useState } from 'react'
import { useAuth } from '../auth/auth-context'
import TransactionFormModal from '../components/TransactionFormModal'

function currentMonthLabel(): string {
  return new Date().toLocaleDateString('en', { month: 'long', year: 'numeric' })
}

/** A first version: it greets the user and names the current month. The totals and charts come with US-07 to US-09. */
export default function DashboardPage() {
  const { user } = useAuth()
  const [month] = useState(currentMonthLabel)
  const [adding, setAdding] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)

  return (
    <>
      <div className="page-header">
        <h1>Dashboard</h1>
        <button type="button" className="btn-small" onClick={() => setAdding(true)}>
          Add transaction
        </button>
      </div>
      <p className="hint">{month}</p>
      {notice && (
        <p role="status" className="notice">
          {notice}
        </p>
      )}
      <p>Welcome, {user?.displayName}. Your totals and charts will show here.</p>

      {adding && (
        <TransactionFormModal
          onClose={() => setAdding(false)}
          onSaved={() => {
            setAdding(false)
            setNotice('Transaction saved.')
          }}
        />
      )}
    </>
  )
}
