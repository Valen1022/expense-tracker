import { useEffect, useState, type FormEvent } from 'react'
import { createCategory, listCategories, updateCategory } from '../api/categories'
import { ApiRequestError } from '../api/client'
import type { Category, CategoryType } from '../api/types'

const NAME_MAX = 60

const SECTIONS: { type: CategoryType; title: string; empty: string }[] = [
  { type: 'EXPENSE', title: 'Expense', empty: 'No expense categories to show.' },
  { type: 'INCOME', title: 'Income', empty: 'No income categories to show.' },
]

/** The same limits as the server, so most mistakes are caught before a request is sent. */
function checkName(name: string): string | null {
  const trimmed = name.trim()
  if (trimmed === '') return 'Enter a name'
  if (trimmed.length > NAME_MAX) return `Use at most ${NAME_MAX} characters`
  return null
}

/** Puts the server's version of a category into the list, keeping creation order. */
function upsert(list: Category[], item: Category): Category[] {
  return [...list.filter((c) => c.id !== item.id), item].sort((a, b) => a.id - b.id)
}

/** The message to show for a failed save: the server's own text for a duplicate or a bad name. */
function saveMessage(error: unknown): string {
  if (error instanceof ApiRequestError) {
    const nameError = error.fieldErrors.find((e) => e.field === 'name')
    return nameError ? `Name ${nameError.message}` : error.message
  }
  return 'Something went wrong. Please try again.'
}

export default function CategoriesPage() {
  const [categories, setCategories] = useState<Category[] | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [showArchived, setShowArchived] = useState(false)

  // One request gets everything, archived included; the switch below only filters what is shown.
  useEffect(() => {
    let cancelled = false
    listCategories({ includeArchived: true })
      .then((list) => {
        if (!cancelled) setCategories(list)
      })
      .catch((error: unknown) => {
        if (!cancelled) setLoadError(error instanceof Error ? error.message : 'Could not load your categories.')
      })
    return () => {
      cancelled = true
    }
  }, [attempt])

  function retry() {
    setLoadError(null)
    setAttempt((n) => n + 1)
  }

  function apply(changed: Category) {
    setCategories((current) => upsert(current ?? [], changed))
  }

  if (loadError !== null) {
    return (
      <>
        <h1>Categories</h1>
        <p role="alert" className="form-error banner-error">
          {loadError}
        </p>
        <button type="button" className="btn-small btn-secondary" onClick={retry}>
          Try again
        </button>
      </>
    )
  }
  if (categories === null) {
    return (
      <p role="status" className="page-status">
        Loading…
      </p>
    )
  }

  const visible = categories.filter((c) => showArchived || !c.archived)

  return (
    <>
      <div className="page-header">
        <h1>Categories</h1>
        <label className="switch">
          <input type="checkbox" checked={showArchived} onChange={(e) => setShowArchived(e.target.checked)} />
          Show archived
        </label>
      </div>
      <p className="hint">Archive a category to hide it from the add form. Transactions you already saved keep it.</p>

      <AddCategoryForm onAdded={apply} />

      <div className="category-grid">
        {SECTIONS.map(({ type, title, empty }) => {
          const rows = visible.filter((c) => c.type === type)
          return (
            <section key={type} aria-labelledby={`${type}-heading`} className="card">
              <h2 id={`${type}-heading`}>{title}</h2>
              {rows.length === 0 ? (
                <p className="hint">{empty}</p>
              ) : (
                <ul className="category-list">
                  {rows.map((category) => (
                    <CategoryRow key={category.id} category={category} onChanged={apply} />
                  ))}
                </ul>
              )}
            </section>
          )
        })}
      </div>
    </>
  )
}

function AddCategoryForm({ onAdded }: { onAdded: (created: Category) => void }) {
  const [name, setName] = useState('')
  const [type, setType] = useState<CategoryType>('EXPENSE')
  const [error, setError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)

  async function onSubmit(event: FormEvent) {
    event.preventDefault()
    const problem = checkName(name)
    setError(problem)
    if (problem !== null) return

    setSaving(true)
    try {
      onAdded(await createCategory({ name: name.trim(), type }))
      setName('')
    } catch (failure) {
      setError(saveMessage(failure))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={onSubmit} noValidate className="card inline-form" aria-label="Add a category">
      <div className="field">
        <label htmlFor="new-name">Name</label>
        <input
          id="new-name"
          type="text"
          value={name}
          onChange={(e) => setName(e.target.value)}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? 'new-name-error' : undefined}
        />
        {error && (
          <small id="new-name-error" className="field-error" role="alert">
            {error}
          </small>
        )}
      </div>
      <div className="field">
        <label htmlFor="new-type">Type</label>
        <select id="new-type" value={type} onChange={(e) => setType(e.target.value as CategoryType)}>
          <option value="EXPENSE">Expense</option>
          <option value="INCOME">Income</option>
        </select>
      </div>
      <div className="field">
        {/* Keeps the button level with the inputs, whose labels sit above them. */}
        <span className="label-spacer" aria-hidden="true">
          &nbsp;
        </span>
        <button type="submit" className="btn-small" disabled={saving}>
          {saving ? 'Adding…' : 'Add category'}
        </button>
      </div>
    </form>
  )
}

function CategoryRow({ category, onChanged }: { category: Category; onChanged: (changed: Category) => void }) {
  const [editing, setEditing] = useState(false)
  const [draft, setDraft] = useState(category.name)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  function startEditing() {
    setDraft(category.name)
    setError(null)
    setEditing(true)
  }

  async function saveName(event: FormEvent) {
    event.preventDefault()
    const problem = checkName(draft)
    if (problem !== null) {
      setError(problem)
      return
    }
    setBusy(true)
    try {
      onChanged(await updateCategory(category.id, { name: draft.trim() }))
      setEditing(false)
      setError(null)
    } catch (failure) {
      setError(saveMessage(failure))
    } finally {
      setBusy(false)
    }
  }

  async function toggleArchived() {
    setBusy(true)
    setError(null)
    try {
      onChanged(await updateCategory(category.id, { archived: !category.archived }))
    } catch (failure) {
      setError(saveMessage(failure))
    } finally {
      setBusy(false)
    }
  }

  if (editing) {
    return (
      <li className="category-row">
        <form onSubmit={saveName} noValidate className="row-edit">
          <input
            type="text"
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            aria-label={`New name for ${category.name}`}
            aria-invalid={error ? true : undefined}
            autoFocus
          />
          <button type="submit" className="btn-small" disabled={busy}>
            Save
          </button>
          <button type="button" className="btn-small btn-secondary" onClick={() => setEditing(false)}>
            Cancel
          </button>
        </form>
        {error && (
          <small className="field-error row-error" role="alert">
            {error}
          </small>
        )}
      </li>
    )
  }

  return (
    <li className={`category-row${category.archived ? ' is-archived' : ''}`}>
      <span className="category-name">{category.name}</span>
      {category.archived && <span className="tag">Archived</span>}
      <span className="row-actions">
        <button
          type="button"
          className="btn-small btn-secondary"
          onClick={startEditing}
          disabled={busy}
          aria-label={`Rename ${category.name}`}
        >
          Rename
        </button>
        <button
          type="button"
          className="btn-small btn-secondary"
          onClick={toggleArchived}
          disabled={busy}
          aria-label={`${category.archived ? 'Restore' : 'Archive'} ${category.name}`}
        >
          {category.archived ? 'Restore' : 'Archive'}
        </button>
      </span>
      {error && (
        <small className="field-error row-error" role="alert">
          {error}
        </small>
      )}
    </li>
  )
}
