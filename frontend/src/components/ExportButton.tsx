import { useState } from 'react'
import { exportTransactions } from '../api/transactions'
import { formatMonthYear } from '../format/date'

/** Downloads every transaction of one month, whatever the other filters say. */
export default function ExportButton({ month }: { month: string }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function download() {
    setBusy(true)
    setError(null)
    try {
      const url = URL.createObjectURL(await exportTransactions(month))
      const link = document.createElement('a')
      link.href = url
      link.download = `transactions-${month}.csv`
      link.click()
      URL.revokeObjectURL(url)
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Could not export.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="export">
      <button type="button" className="btn-small btn-secondary" disabled={busy} onClick={() => void download()}>
        Export {formatMonthYear(month)} (CSV)
      </button>
      {error !== null && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
    </div>
  )
}
