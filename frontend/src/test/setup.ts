import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

/**
 * jsdom does no layout, so a chart that sizes itself from the box around it would see 0 by 0 and draw nothing.
 * Recharts reads that size from clientWidth and clientHeight and watches it with a ResizeObserver, so the tests
 * give every element a fixed box and an observer that never reports a change.
 */
Object.defineProperty(HTMLElement.prototype, 'clientWidth', { configurable: true, get: () => 600 })
Object.defineProperty(HTMLElement.prototype, 'clientHeight', { configurable: true, get: () => 240 })
globalThis.ResizeObserver = class implements ResizeObserver {
  observe() {}
  unobserve() {}
  disconnect() {}
}

afterEach(() => {
  cleanup()
  // Each test starts signed out.
  localStorage.clear()
})
