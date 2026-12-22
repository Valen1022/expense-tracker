import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { errorBody, jsonResponse, stubApi } from '../test/helpers'
import ExportButton from './ExportButton'

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('ExportButton (US-13)', () => {
  it('asks for the month and downloads the file under its name', async () => {
    const api = stubApi({ 'GET /transactions/export?month=2026-12': () => new Response('date,type') })
    URL.createObjectURL = vi.fn(() => 'blob:x')
    URL.revokeObjectURL = vi.fn()
    const names: string[] = []
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      names.push(this.download)
    })
    render(<ExportButton month="2026-12" />)

    await userEvent.setup().click(screen.getByRole('button', { name: 'Export December 2026 (CSV)' }))

    await waitFor(() => expect(names).toEqual(['transactions-2026-12.csv']))
    expect(api).toHaveBeenCalledTimes(1)
  })

  it('shows the server message when the export fails', async () => {
    stubApi({
      'GET /transactions/export?month=2026-12': () => jsonResponse(500, errorBody(500, 'Unexpected error')),
    })
    render(<ExportButton month="2026-12" />)

    await userEvent.setup().click(screen.getByRole('button'))

    expect(await screen.findByRole('alert')).toHaveTextContent('Unexpected error')
  })
})
