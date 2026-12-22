const PATHS = {
  home: 'M3 11l9-8 9 8M5 10v10h14V10',
  list: 'M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01',
  tag: 'M3 12V3h9l9 9-9 9zM7.5 7.5h.01',
  gauge: 'M4 19a9 9 0 1 1 16 0M12 15l4-5',
  food: 'M6 3v6a3 3 0 0 0 6 0V3M9 3v18M18 3c-2 1-3 4-3 8h3v10',
  transport: 'M5 16V6a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v10zM5 11h14M8 16v3M16 16v3',
  bill: 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6',
  bag: 'M5 8h14l-1 13H6zM9 8V6a3 3 0 0 1 6 0v2',
  health: 'M9 4h6v5h5v6h-5v5H9v-5H4V9h5z',
  play: 'M4 5h16v14H4zM10 9l5 3-5 3z',
  book: 'M4 5c3-1 6-1 8 1 2-2 5-2 8-1v13c-3-1-6-1-8 1-2-2-5-2-8-1zM12 6v13',
  money: 'M3 6h18v12H3zM12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z',
  other: 'M6 12h.01M12 12h.01M18 12h.01',
  up: 'M12 19V5M6 11l6-6 6 6',
  down: 'M12 5v14M6 13l6 6 6-6',
} as const

export type IconName = keyof typeof PATHS

/** A small line drawing for the eye only: it has no text, and screen readers skip it. */
export default function Icon({ name }: { name: IconName }) {
  return (
    <svg className="icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false">
      <path d={PATHS[name]} />
    </svg>
  )
}
