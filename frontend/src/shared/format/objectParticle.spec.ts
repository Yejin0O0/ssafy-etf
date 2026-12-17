import { describe, expect, it } from 'vitest'

import { objectParticle } from './objectParticle'

// 목적격 조사 '을/를'. 앞말의 끝소리에 받침이 있으면 '을', 없으면 '를'이다
describe('objectParticle', () => {
  it('한글로 끝나면 끝 글자 받침으로 고른다', () => {
    expect(objectParticle('테스트지수')).toBe('를')
    expect(objectParticle('테스트 반도체')).toBe('를')
    expect(objectParticle('테스트 배당성장')).toBe('을')
  })

  it('숫자로 끝나면 읽는 소리로 고른다', () => {
    expect(objectParticle('테스트지수 200')).toBe('을')
    expect(objectParticle('테스트지수 150')).toBe('을')
    expect(objectParticle('테스트지수 2')).toBe('를')
    expect(objectParticle('테스트지수 5')).toBe('를')
    expect(objectParticle('테스트지수 3')).toBe('을')
  })

  it('영문으로 끝나면 끝 글자를 알파벳 이름으로 읽어 고른다', () => {
    expect(objectParticle('TESTI')).toBe('를')
    expect(objectParticle('테스트 ESG')).toBe('를')
    expect(objectParticle('테스트 Momentum')).toBe('을')
    expect(objectParticle('테스트 TR')).toBe('을')
  })

  it('끝의 괄호·공백 같은 기호는 건너뛰고 앞 글자로 고른다', () => {
    expect(objectParticle('테스트지수(PR)')).toBe('을')
    expect(objectParticle('테스트지수(H) ')).toBe('를')
  })

  it('읽을 글자가 없으면 을을 쓴다', () => {
    expect(objectParticle('')).toBe('을')
    expect(objectParticle('()')).toBe('을')
  })
})
