import type { IconName } from './Icon'

const RULES: Array<[RegExp, IconName]> = [
  [/food|drink|meal|makan/i, 'food'],
  [/transport|fuel|travel|bensin/i, 'transport'],
  [/bill|utilit|rent|listrik/i, 'bill'],
  [/shop|belanja/i, 'bag'],
  [/health|medic/i, 'health'],
  [/entertain|game|movie/i, 'play'],
  [/educat|book|school|course/i, 'book'],
  [/salary|gift|income|gaji|bonus/i, 'money'],
]

/** Categories are named by the user, so the picture is guessed from the name and falls back to three dots. */
export function categoryIcon(name: string): IconName {
  return RULES.find(([pattern]) => pattern.test(name))?.[1] ?? 'other'
}
