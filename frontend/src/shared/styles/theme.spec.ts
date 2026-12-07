import { readFileSync } from 'node:fs'
import { describe, expect, it } from 'vitest'

import { parseThemeTokens } from './parseThemeTokens'

// 디자인 토큰이 문서와 같고, 글자 대비와 상승·하락 색 구분이 지켜지는지 확인한다.
const themeCss = readFileSync('src/shared/styles/theme.css', 'utf8')
const color = Object.fromEntries(parseThemeTokens(themeCss).colors.map((c) => [c.name, c.value]))

const channels = (hex: string) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255)
const linear = (c: number) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4)
const luminance = (hex: string) => {
  const [r, g, b] = channels(hex).map(linear) as [number, number, number]
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
const contrast = (a: string, b: string) => {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x) as [number, number]
  return (hi + 0.05) / (lo + 0.05)
}
function lab(hex: string) {
  const [r, g, b] = channels(hex).map(linear) as [number, number, number]
  const f = (t: number) => (t > 216 / 24389 ? Math.cbrt(t) : ((24389 / 27) * t + 16) / 116)
  const x = f((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047)
  const y = f(0.2126 * r + 0.7152 * g + 0.0722 * b)
  const z = f((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883)
  return [116 * y - 16, 500 * (x - y), 200 * (y - z)] as const
}
/** CIEDE2000 색 차이 */
function deltaE(h1: string, h2: string) {
  const [L1, a1, b1] = lab(h1)
  const [L2, a2, b2] = lab(h2)
  const rad = Math.PI / 180
  const Cb = (Math.hypot(a1, b1) + Math.hypot(a2, b2)) / 2
  const G = 0.5 * (1 - Math.sqrt(Cb ** 7 / (Cb ** 7 + 25 ** 7)))
  const ap1 = (1 + G) * a1
  const ap2 = (1 + G) * a2
  const C1 = Math.hypot(ap1, b1)
  const C2 = Math.hypot(ap2, b2)
  const hue = (b: number, a: number) => (Math.atan2(b, a) / rad + 360) % 360
  const h1p = hue(b1, ap1)
  const h2p = hue(b2, ap2)
  let dh = h2p - h1p
  if (C1 * C2 === 0) dh = 0
  else if (dh > 180) dh -= 360
  else if (dh < -180) dh += 360
  const dH = 2 * Math.sqrt(C1 * C2) * Math.sin((dh / 2) * rad)
  const Lb = (L1 + L2) / 2
  const Cpb = (C1 + C2) / 2
  let hb = h1p + h2p
  if (C1 * C2 !== 0) {
    if (Math.abs(h1p - h2p) > 180) hb += hb < 360 ? 360 : -360
    hb /= 2
  }
  const T =
    1 -
    0.17 * Math.cos((hb - 30) * rad) +
    0.24 * Math.cos(2 * hb * rad) +
    0.32 * Math.cos((3 * hb + 6) * rad) -
    0.2 * Math.cos((4 * hb - 63) * rad)
  const Sl = 1 + (0.015 * (Lb - 50) ** 2) / Math.sqrt(20 + (Lb - 50) ** 2)
  const Sc = 1 + 0.045 * Cpb
  const Sh = 1 + 0.015 * Cpb * T
  const Rt =
    -2 *
    Math.sqrt(Cpb ** 7 / (Cpb ** 7 + 25 ** 7)) *
    Math.sin(60 * Math.exp(-(((hb - 275) / 25) ** 2)) * rad)
  const dL = (L2 - L1) / Sl
  const dC = (C2 - C1) / Sc
  const dHs = dH / Sh
  return Math.sqrt(dL ** 2 + dC ** 2 + dHs ** 2 + Rt * dC * dHs)
}

describe('디자인 토큰', () => {
  it('docs/design/design-system.md의 토큰 블록이 theme.css와 같다', () => {
    const doc = readFileSync('../docs/design/design-system.md', 'utf8')
    const blocks = [...doc.matchAll(/```css\n([\s\S]*?)```/g)]
    expect(blocks).toHaveLength(1)
    expect(blocks[0]![1]).toBe(themeCss)
  })

  it.each(['ink', 'ink-body', 'ink-label', 'ink-sub', 'ink-mute'])(
    '%s 글자는 surface·page·sunken 위에서 4.5:1 이상이다',
    (fg) => {
      for (const bg of ['surface', 'page', 'sunken']) {
        expect(contrast(color[fg]!, color[bg]!)).toBeGreaterThanOrEqual(4.5)
      }
    },
  )

  it('흰 글자는 ink·brand·card 위에서 4.5:1 이상이다', () => {
    for (const bg of ['ink', 'brand', 'card']) {
      expect(contrast(color.white!, color[bg]!)).toBeGreaterThanOrEqual(4.5)
    }
  })

  it('주의 글자는 주의 바탕 위에서, 상승·하락은 흰 바탕 위에서 4.5:1 이상이다', () => {
    expect(contrast(color.caution!, color['caution-soft']!)).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color.up!, color.surface!)).toBeGreaterThanOrEqual(4.5)
    expect(contrast(color.down!, color.surface!)).toBeGreaterThanOrEqual(4.5)
  })

  it('하락색은 브랜드 블루와 눈으로 구분된다 (CIEDE2000 20 이상, 포커스색과 10 이상)', () => {
    expect(deltaE(color.down!, color.brand!)).toBeGreaterThanOrEqual(20)
    expect(deltaE(color.down!, color.focus!)).toBeGreaterThanOrEqual(10)
  })
})
