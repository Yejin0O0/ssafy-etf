import { describe, expect, it } from 'vitest'

import {
  COMPARE_MAX,
  addCompareCode,
  parseCompareCodes,
  pickCompareCodes,
  removeCompareCode,
} from './compareCodes'

describe('parseCompareCodes (CMP-01 보충: 주소 정리)', () => {
  it('주소 codes를 쉼표로 나눠 순서대로 담는다', () => {
    expect(parseCompareCodes('000001,000002')).toEqual({
      codes: ['000001', '000002'],
      dropped: false,
    })
  })

  it('codes가 없거나 비었으면 0개이고 버린 것이 없다', () => {
    expect(parseCompareCodes(undefined)).toEqual({ codes: [], dropped: false })
    expect(parseCompareCodes('')).toEqual({ codes: [], dropped: false })
  })

  it('종목코드 형식(영문 대문자·숫자 6자리)이 아닌 코드는 버리고 버렸다고 표시한다', () => {
    expect(parseCompareCodes('000001,abc,00000')).toEqual({ codes: ['000001'], dropped: true })
  })

  it('중복 코드는 앞의 하나만 남기고 버렸다고 표시한다', () => {
    expect(parseCompareCodes('000001,000001,00A0B0')).toEqual({
      codes: ['000001', '00A0B0'],
      dropped: true,
    })
  })

  it('3개 이상이어도 자르지 않는다. 없는 코드는 조회해야 알 수 있어 자르는 것은 pickCompareCodes가 한다', () => {
    expect(parseCompareCodes('bad,000001,000001,000002,000003')).toEqual({
      codes: ['000001', '000002', '000003'],
      dropped: true,
    })
  })

  it('codes가 여러 번 오면 이어 붙여 읽는다', () => {
    expect(parseCompareCodes(['000001', null, '000002'])).toEqual({
      codes: ['000001', '000002'],
      dropped: false,
    })
  })
})

describe('pickCompareCodes (CMP-01 보충: 주소 정리)', () => {
  it('없는 코드를 버린 뒤 앞의 2개를 고른다', () => {
    expect(pickCompareCodes(['000009', '000001', '000002', '000003'], ['000009'])).toEqual([
      '000001',
      '000002',
    ])
  })

  it('없는 코드가 없으면 앞의 2개다', () => {
    expect(pickCompareCodes(['000001', '000002', '000003'], [])).toEqual(['000001', '000002'])
  })
})

describe('addCompareCode·removeCompareCode (CMP-01 보충: 담기와 빼기)', () => {
  it('최대 개수는 2개다', () => {
    expect(COMPARE_MAX).toBe(2)
  })

  it('담으면 뒤에 붙인다', () => {
    expect(addCompareCode(['000001'], '000002')).toEqual(['000001', '000002'])
  })

  it('이미 담긴 ETF는 다시 담지 않는다', () => {
    expect(addCompareCode(['000001'], '000001')).toEqual(['000001'])
  })

  it('2개가 차면 더 담지 않는다', () => {
    expect(addCompareCode(['000001', '000002'], '000003')).toEqual(['000001', '000002'])
  })

  it('빼면 그 코드만 빠지고 나머지 순서는 그대로다', () => {
    expect(removeCompareCode(['000001', '000002'], '000001')).toEqual(['000002'])
  })
})
