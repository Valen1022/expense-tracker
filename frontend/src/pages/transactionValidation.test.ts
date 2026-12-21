import { describe, expect, it } from 'vitest'
import { parseAmount, validateTransaction, withFieldLabel } from './transactionValidation'

const VALID = { amount: '15000', date: '2026-12-21', categoryId: '3', note: '' }

describe('parseAmount', () => {
  it.each([
    ['15000', 15000],
    ['  15000.5 ', 15000.5],
    ['0.01', 0.01],
    ['999999999999.99', 999999999999.99],
  ])('accepts %s', (text, value) => {
    expect(parseAmount(text)).toEqual({ value })
  })

  it.each([
    ['', 'Enter an amount'],
    ['   ', 'Enter an amount'],
    ['0', 'Enter an amount greater than 0'],
    ['0.00', 'Enter an amount greater than 0'],
    ['10.123', 'Use at most 2 decimal places'],
    ['1000000000000', 'Use at most 999999999999.99'],
  ])('refuses "%s" with a plain message', (text, error) => {
    expect(parseAmount(text)).toEqual({ error })
  })

  it.each(['-5', '15,50', '1,500', 'abc', '1e5', '.5', '5.', '1 000', 'Rp 15000'])(
    'refuses "%s" because it is not digits and a dot',
    (text) => {
      expect(parseAmount(text)).toEqual({
        error: 'Use digits and a dot for decimals, for example 15000 or 15000.50',
      })
    },
  )

  it('refuses a thousands dot instead of reading 15.000 as 15', () => {
    expect(parseAmount('15.000')).toEqual({ error: 'Use at most 2 decimal places' })
    expect(parseAmount('1.500')).toEqual({ error: 'Use at most 2 decimal places' })
  })
})

describe('validateTransaction', () => {
  it('builds the request, trimming the note and sending a blank one as null', () => {
    expect(validateTransaction(VALID).request).toEqual({
      categoryId: 3,
      amount: 15000,
      transactionDate: '2026-12-21',
      note: null,
    })
    expect(validateTransaction({ ...VALID, note: '  lunch  ' }).request?.note).toBe('lunch')
  })

  it('reports every problem at once and builds no request', () => {
    const { errors, request } = validateTransaction({ amount: '', date: '', categoryId: '', note: 'x'.repeat(256) })
    expect(request).toBeNull()
    expect(errors).toEqual({
      amount: 'Enter an amount',
      transactionDate: 'Choose a date',
      categoryId: 'Choose a category',
      note: 'Use at most 255 characters',
    })
  })

  it('keeps dates inside 2000 to 2099, boundaries included', () => {
    expect(validateTransaction({ ...VALID, date: '2000-01-01' }).request).not.toBeNull()
    expect(validateTransaction({ ...VALID, date: '2099-12-31' }).request).not.toBeNull()
    expect(validateTransaction({ ...VALID, date: '1999-12-31' }).errors.transactionDate).toBe('Use a date from 2000 to 2099')
    expect(validateTransaction({ ...VALID, date: '2100-01-01' }).errors.transactionDate).toBe('Use a date from 2000 to 2099')
    expect(validateTransaction({ ...VALID, date: '275760-09-13' }).errors.transactionDate).toBe('Choose a date')
  })

  it('accepts a note of exactly 255 characters', () => {
    expect(validateTransaction({ ...VALID, note: 'x'.repeat(255) }).request).not.toBeNull()
  })
})

describe('withFieldLabel', () => {
  it('puts the field name before the server message', () => {
    expect(withFieldLabel('categoryId', 'is archived; choose an active category')).toBe(
      'Category is archived; choose an active category',
    )
  })
})
