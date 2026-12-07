import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { parseThemeTokens } from './parseThemeTokens'

// Vitest는 CSS를 처리하지 않아 ?raw import가 빈 문자열이 되므로 파일을 직접 읽는다
const themeCss = readFileSync('src/shared/styles/theme.css', 'utf8')

const sample = `@theme {
  --color-*: initial;
  --color-ink: #0e1638; /* 글자 */
  --color-brand: #2433d6;
  --text-15: 0.9375rem;
  --text-15--line-height: 1.6;
  --radius-lg: 12px;
  --shadow-hover: 0 18px 30px -20px rgb(14 22 56 / 0.4);
}`

describe('parseThemeTokens', () => {
  it('색 토큰을 선언 순서대로 이름과 값으로 뽑는다', () => {
    expect(parseThemeTokens(sample).colors).toEqual([
      { name: 'ink', value: '#0e1638' },
      { name: 'brand', value: '#2433d6' },
    ])
  })

  it('initial 초기화 줄과 line-height 줄은 토큰으로 세지 않는다', () => {
    const t = parseThemeTokens(sample)
    expect(t.colors.map((c) => c.name)).not.toContain('*')
    expect(t.text).toEqual([{ name: '15', value: '0.9375rem', px: 15 }])
  })

  it('모서리와 그림자를 뽑는다', () => {
    const t = parseThemeTokens(sample)
    expect(t.radius).toEqual([{ name: 'lg', value: '12px' }])
    expect(t.shadow).toEqual([{ name: 'hover', value: '0 18px 30px -20px rgb(14 22 56 / 0.4)' }])
  })

  it('실제 theme.css에서 색 39개, 글자 크기 10단계를 읽는다', () => {
    const t = parseThemeTokens(themeCss)
    expect(t.colors).toHaveLength(39)
    expect(t.text.map((s) => s.px)).toEqual([12, 13, 14, 15, 16, 18, 20, 24, 30, 44])
    expect(t.colors.find((c) => c.name === 'down')?.value).toBe('#0e6fb3')
  })
})
