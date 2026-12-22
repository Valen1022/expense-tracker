/** How many colours the donut has before it starts again. The legend names every slice, so a repeat never hides which is which. */
export const COLOR_COUNT = 12

/** The class that gives a slice and its legend swatch the same colour. The colours themselves live in index.css. */
export function colorClass(index: number): string {
  return `chart-color-${index % COLOR_COUNT}`
}
