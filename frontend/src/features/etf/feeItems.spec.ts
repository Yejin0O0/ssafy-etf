import { describe, expect, it } from 'vitest'

import { feeItems } from './feeItems'
import type { EtfDetailFees } from './types'

const fees: EtfDetailFees = {
  totalFee: 0.0045,
  ter: 0.0052,
  tradingCost: 0.0011,
  baseDate: '2026-11-30',
  source: 'ETFRO',
  delayed: false,
}

describe('feeItems', () => {
  it('총보수·합성총보수·거래비용 순서이고 총보수만 기본으로 보이는 항목이다', () => {
    const items = feeItems(fees, {})
    expect(items.map((i) => i.label)).toEqual(['총보수', '합성총보수(TER)', '거래비용'])
    expect(items.map((i) => i.primary)).toEqual([true, false, false])
  })

  it('세 값을 각각 보수 자릿수로 표시하고 더한 값은 만들지 않는다', () => {
    const items = feeItems(fees, {})
    expect(items.map((i) => i.text)).toEqual(['0.45%', '0.52%', '0.11%'])
    expect(items).toHaveLength(3)
  })

  it('항목마다 ⓘ 설명이 있다', () => {
    expect(feeItems(fees, {}).every((i) => i.tip.length > 0)).toBe(true)
  })

  it('값이 없고 결측 사유가 없으면 -와 미확인 툴팁이다', () => {
    expect(feeItems({ ...fees, ter: null }, {})[1]).toMatchObject({ text: '-', missing: true })
  })

  it('결측 사유가 있으면 그 사유 문구를 보이고 미확인으로 보지 않는다', () => {
    const items = feeItems({ ...fees, tradingCost: null }, { 'fees.tradingCost': 'NOT_APPLICABLE' })
    expect(items[2]).toMatchObject({ text: '해당 없음', missing: false })
  })
})
