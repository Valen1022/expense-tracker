import type { CategoryType } from '../api/types'

function idr(fractionDigits: number): Intl.NumberFormat {
  return new Intl.NumberFormat('id-ID', {
    style: 'currency',
    currency: 'IDR',
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  })
}

const WHOLE = idr(0)
const WITH_CENTS = idr(2)

/** Rupiah the way Indonesians write it: "Rp 15.000". Cents show only when the amount has them. */
export function formatMoney(amount: number): string {
  return (Number.isInteger(amount) ? WHOLE : WITH_CENTS).format(amount)
}

const COMPACT = new Intl.NumberFormat('id-ID', { notation: 'compact', maximumFractionDigits: 1 })

/** A short label for a chart axis: "500 rb" for five hundred thousand, "1,5 jt" for one and a half million. */
export function formatAxisMoney(amount: number): string {
  return COMPACT.format(amount)
}

/** Income gets a plus and expense a minus, so the meaning never rests on colour alone. */
export function formatSigned(amount: number, type: CategoryType): string {
  return `${type === 'INCOME' ? '+' : '-'}${formatMoney(amount)}`
}
