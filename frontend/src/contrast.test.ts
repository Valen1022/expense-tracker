import { describe, expect, it } from 'vitest'
import { COLOR_COUNT } from './components/chartData'
import css from './index.css?raw'

/**
 * NFR-08: text has a contrast of at least 4.5:1 with what is behind it. Charts and other shapes that carry
 * meaning need 3:1. The colours are read from index.css, so a new palette is checked the moment it is written.
 * If a variable is renamed there, rename it here too: the first test fails when one goes missing.
 */

type Rgb = [number, number, number]

function parse(hex: string): Rgb {
  const value = hex.replace('#', '')
  return [0, 2, 4].map((start) => parseInt(value.slice(start, start + 2), 16)) as Rgb
}

function luminance([red, green, blue]: Rgb): number {
  const [r, g, b] = [red, green, blue].map((channel) => {
    const level = channel / 255
    return level <= 0.03928 ? level / 12.92 : ((level + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function ratio(first: Rgb, second: Rgb): number {
  const [light, dark] = [luminance(first), luminance(second)].sort((a, b) => b - a)
  return (light + 0.05) / (dark + 0.05)
}

/** What `color-mix(in srgb, top share%, transparent)` looks like on a solid background. */
function over(top: Rgb, share: number, background: Rgb): Rgb {
  return top.map((channel, index) => Math.round(channel * share + background[index] * (1 - share))) as Rgb
}

const rootBlock = css.slice(css.indexOf(':root'), css.indexOf('}', css.indexOf(':root')))
const palette = Object.fromEntries([...rootBlock.matchAll(/--([a-z-]+):\s*(#[0-9a-fA-F]{6});/g)].map(([, name, hex]) => [name, parse(hex)]))
const chartColors = [...css.matchAll(/\.chart-color-(\d+)\s*\{\s*--chart-color:\s*(#[0-9a-fA-F]{6});/g)]
  .sort((a, b) => Number(a[1]) - Number(b[1]))
  .map(([, , hex]) => parse(hex))

function colour(name: string): Rgb {
  const found = palette[name]
  if (!found) throw new Error(`index.css has no --${name} in :root`)
  return found
}

describe('the contrast check itself', () => {
  it('measures the ratios WCAG gives as examples', () => {
    expect(ratio(parse('#000000'), parse('#ffffff'))).toBeCloseTo(21, 1)
    expect(ratio(parse('#767676'), parse('#ffffff'))).toBeCloseTo(4.54, 2)
    expect(ratio(parse('#777777'), parse('#ffffff'))).toBeCloseTo(4.48, 2)
  })

  it('finds every colour the checks below rely on', () => {
    for (const name of ['bg', 'surface', 'text', 'muted', 'border', 'primary', 'primary-text', 'danger', 'ok-bg', 'ok-text', 'warn-bg', 'warn-text', 'danger-bg']) {
      expect(() => colour(name), name).not.toThrow()
    }
    expect(chartColors).toHaveLength(COLOR_COUNT)
  })
})

describe('text contrast (at least 4.5:1)', () => {
  // [text colour, background colour, where it is used]
  const pairs: Array<[string, string, string]> = [
    ['text', 'bg', 'body text on the page'],
    ['text', 'surface', 'body text on cards and the top bar'],
    ['muted', 'bg', 'hints on the page'],
    ['muted', 'surface', 'hints, labels and the inactive menu on cards and the top bar'],
    ['text', 'border', 'the small "Archived" pill'],
    ['primary', 'bg', 'links on the page'],
    ['primary', 'surface', 'links on cards'],
    ['primary-text', 'primary', 'text on a blue button'],
    ['danger', 'bg', 'errors and expense amounts on the page'],
    ['danger', 'surface', 'errors and expense amounts on cards'],
    ['danger', 'danger-bg', 'the error banner'],
    ['ok-text', 'ok-bg', 'the saved notice'],
    ['ok-text', 'surface', 'income amounts on cards'],
    ['warn-text', 'warn-bg', 'the warning notice'],
  ]

  it.each(pairs)('%s on %s (%s)', (text, background, _use) => {
    expect(ratio(colour(text), colour(background))).toBeGreaterThanOrEqual(4.5)
  })

  it.each(['surface', 'bg'])('the blue of the current menu item on its light blue wash over %s', (under) => {
    const wash = over(colour('primary'), 0.12, colour(under))
    expect(ratio(colour('primary'), wash)).toBeGreaterThanOrEqual(4.5)
  })

  it('white on the red delete button', () => {
    expect(ratio(parse('#ffffff'), colour('danger'))).toBeGreaterThanOrEqual(4.5)
  })
})

describe('every text colour written in the stylesheet', () => {
  /** Each rule that sets a text colour, with what it sits on: its own background, or else the page and the cards. */
  function declared(): Array<{ selector: string; text: Rgb; behind: Rgb[] }> {
    const source = css.replace(/\/\*[\s\S]*?\*\//g, '')
    const found: Array<{ selector: string; text: Rgb; behind: Rgb[] }> = []
    for (const [, selector, body] of source.matchAll(/([^{}]+)\{([^{}]*)\}/g)) {
      const text = /(?:^|[;\s])color:\s*([^;]+)/.exec(body)?.[1].trim()
      if (text === undefined || text === 'inherit' || text === 'currentColor') continue
      const background = /(?:^|[;\s])background(?:-color)?:\s*([^;]+)/.exec(body)?.[1].trim()
      found.push({
        selector: selector.trim().replace(/\s+/g, ' '),
        text: solid(text, selector),
        behind: background === undefined ? [colour('bg'), colour('surface')] : backgrounds(background, selector),
      })
    }
    return found
  }

  function solid(value: string, selector: string): Rgb {
    const variable = /^var\(--([a-z-]+)\)$/.exec(value)?.[1]
    if (variable) return colour(variable)
    if (/^#[0-9a-fA-F]{6}$/.test(value)) return parse(value)
    throw new Error(`${selector.trim()}: cannot check the text colour "${value}"; use a variable or a six-digit hex colour`)
  }

  function backgrounds(value: string, selector: string): Rgb[] {
    const wash = /^color-mix\(in srgb,\s*var\(--([a-z-]+)\)\s+(\d+)%,\s*transparent\)$/.exec(value)
    if (wash) return [colour('bg'), colour('surface')].map((under) => over(colour(wash[1]), Number(wash[2]) / 100, under))
    if (/^var\(--[a-z-]+\)$|^#[0-9a-fA-F]{6}$/.test(value)) return [solid(value, selector)]
    return [colour('bg'), colour('surface')] // something that is not a flat colour, such as a dark backdrop with no text on it
  }

  it('is read from the stylesheet and is not empty', () => {
    expect(declared().length).toBeGreaterThan(15)
  })

  it('has at least 4.5:1 against everything it can sit on', () => {
    const tooFaint = declared().flatMap(({ selector, text, behind }) =>
      behind.filter((background) => ratio(text, background) < 4.5).map((background) => `${selector} (${ratio(text, background).toFixed(2)}:1)`),
    )
    expect(tooFaint).toEqual([])
  })
})

describe('contrast of what is drawn (at least 3:1 against a card)', () => {
  it('keeps every chart colour apart from the card behind it', () => {
    chartColors.forEach((chart, index) => {
      expect(ratio(chart, colour('surface')), `chart colour ${index}`).toBeGreaterThanOrEqual(3)
    })
  })

  it('keeps the bars of the daily chart apart from the card behind them', () => {
    expect(ratio(colour('danger'), colour('surface'))).toBeGreaterThanOrEqual(3)
  })
})
