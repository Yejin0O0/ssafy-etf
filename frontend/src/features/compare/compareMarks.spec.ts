import { describe, expect, it } from 'vitest'

import { compareMarks, type CompareMarkInput } from './compareMarks'

const etf = (overrides: Partial<CompareMarkInput> = {}): CompareMarkInput => ({
  netAssets: 100,
  totalFee: 0.005,
  delisted: false,
  ...overrides,
})

describe('compareMarks (CMP-02)', () => {
  it('순자산총액이 큰 쪽에 더 큼, 총보수가 낮은 쪽에 더 낮음을 붙인다', () => {
    expect(compareMarks(etf({ netAssets: 200, totalFee: 0.007 }), etf())).toEqual({
      netAssets: ['더 큼', null],
      totalFee: [null, '더 낮음'],
    })
  })

  it('두 값이 같으면 붙이지 않는다', () => {
    expect(compareMarks(etf(), etf())).toEqual({ netAssets: [null, null], totalFee: [null, null] })
  })

  it('한쪽 값이 없으면 그 항목은 붙이지 않는다', () => {
    expect(compareMarks(etf({ netAssets: null }), etf({ totalFee: 0.001 }))).toEqual({
      netAssets: [null, null],
      totalFee: [null, '더 낮음'],
    })
  })

  it('상장폐지 열이 있으면 어느 쪽에도 붙이지 않는다', () => {
    expect(compareMarks(etf({ netAssets: 200, delisted: true }), etf())).toEqual({
      netAssets: [null, null],
      totalFee: [null, null],
    })
  })

  it('ETF가 하나뿐이면 붙이지 않는다', () => {
    expect(compareMarks(etf(), null)).toEqual({ netAssets: [null, null], totalFee: [null, null] })
  })
})
