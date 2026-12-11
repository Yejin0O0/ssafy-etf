import { describe, expect, it } from 'vitest'
import { questionIllustration } from './questionIllustrations'

const IDS = Array.from({ length: 11 }, (_, i) => `q${String(i + 1).padStart(2, '0')}`)

describe('questionIllustration', () => {
  it('q01~q11은 문항마다 다른 그림이 있다', () => {
    const svgs = IDS.map(questionIllustration)
    for (const svg of svgs) expect(svg).toMatch(/^<svg [^>]*aria-hidden="true"/)
    expect(new Set(svgs).size).toBe(IDS.length)
  })

  it('없는 문항 ID면 그림이 없다', () => {
    expect(questionIllustration('q12')).toBeUndefined()
    expect(questionIllustration('테스트')).toBeUndefined()
  })
})
