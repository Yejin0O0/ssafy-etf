import { describe, expect, it } from 'vitest'

import {
  compareCandidatePath,
  holdingOverlapReason,
  sameIndexReason,
} from './compareCandidateReasons'

describe('sameIndexReason (CMP-03 보충: 같은 지수 ETF)', () => {
  it('지수명과 총보수로 같은 {지수명}을 따라요 · 총보수 {값}을 만든다', () => {
    expect(sameIndexReason({ indexName: '테스트지수 200', totalFee: 0.0005 })).toBe(
      '같은 테스트지수 200을 따라요 · 총보수 0.05%',
    )
  })

  it('지수명 끝소리에 받침이 없으면 조사를 를로 쓴다', () => {
    expect(sameIndexReason({ indexName: '테스트 반도체', totalFee: 0.0045 })).toBe(
      '같은 테스트 반도체를 따라요 · 총보수 0.45%',
    )
    expect(sameIndexReason({ indexName: 'TESTI', totalFee: null })).toBe('같은 TESTI를 따라요')
  })

  it('총보수가 없으면 앞 문장만 쓴다', () => {
    expect(sameIndexReason({ indexName: '테스트지수 200', totalFee: null })).toBe(
      '같은 테스트지수 200을 따라요',
    )
  })

  it('총보수 0은 없는 값이 아니라 0%로 쓴다', () => {
    expect(sameIndexReason({ indexName: '테스트지수 100', totalFee: 0 })).toBe(
      '같은 테스트지수 100을 따라요 · 총보수 0%',
    )
  })
})

describe('holdingOverlapReason (CMP-03 보충: 주요 종목 겹침 ETF)', () => {
  it('겹친 종목명이 2개면 상위 10개 중 {N}개가 같아요 · {종목1}, {종목2} 외를 만든다', () => {
    expect(
      holdingOverlapReason({ overlapCount: 6, overlapNames: ['테스트종목A', '테스트종목B'] }),
    ).toBe('상위 10개 중 6개가 같아요 · 테스트종목A, 테스트종목B 외')
  })

  it('이름 있는 겹친 종목이 1개뿐이면 그 1개 뒤에 외를 붙인다', () => {
    expect(holdingOverlapReason({ overlapCount: 3, overlapNames: ['테스트종목A'] })).toBe(
      '상위 10개 중 3개가 같아요 · 테스트종목A 외',
    )
  })

  it('이름 있는 겹친 종목이 없으면 앞 문장만 쓴다', () => {
    expect(holdingOverlapReason({ overlapCount: 4, overlapNames: [] })).toBe(
      '상위 10개 중 4개가 같아요',
    )
  })
})

describe('compareCandidatePath (CMP-03)', () => {
  it('기준 ETF를 첫 번째로 둔 /compare?codes={기준},{대상} 주소를 만든다', () => {
    expect(compareCandidatePath('000000', '111111')).toBe('/compare?codes=000000,111111')
  })
})
