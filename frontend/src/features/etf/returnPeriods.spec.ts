import { describe, expect, it } from 'vitest'

import { returnPeriods } from './returnPeriods'
import type { EtfDetailReturns } from './types'

const returns: EtfDetailReturns = {
  oneMonth: 0.0123,
  threeMonth: -0.0045,
  oneYear: 0.12,
  twoYear: null,
  baseDate: '2026-12-10',
  source: 'ETFRO',
  delayed: false,
}

describe('returnPeriods', () => {
  it('1개월·3개월·1년·2년 순서이고 1년만 강조한다', () => {
    const periods = returnPeriods(returns, '2020-01-02')
    expect(periods.map((p) => p.label)).toEqual(['1개월', '3개월', '1년', '2년'])
    expect(periods.map((p) => p.emphasized)).toEqual([false, false, true, false])
  })

  it('수익률을 부호 붙은 퍼센트로 표시한다', () => {
    expect(
      returnPeriods(returns, '2020-01-02')
        .map((p) => p.text)
        .slice(0, 3),
    ).toEqual(['+1.23%', '−0.45%', '+12.00%'])
  })

  it('값이 없는 기간은 -이고, 상장 기간이 충분하면 미확인 툴팁을 붙인다', () => {
    const twoYear = returnPeriods(returns, '2020-01-02')[3]
    expect(twoYear).toMatchObject({ text: '-', listedNote: null, missing: true })
  })

  it('상장일부터 기준일까지가 그 기간보다 짧으면 상장 N개월을 함께 표시하고 미확인으로 보지 않는다', () => {
    const empty = { ...returns, oneYear: null, twoYear: null }
    const [, , oneYear, twoYear] = returnPeriods(empty, '2026-04-15')
    expect(oneYear).toMatchObject({ text: '-', listedNote: '상장 7개월', missing: false })
    expect(twoYear).toMatchObject({ text: '-', listedNote: '상장 7개월', missing: false })
  })

  it('상장한 지 한 달이 안 됐으면 상장 1개월 미만으로 표시한다', () => {
    const empty = { ...returns, oneMonth: null }
    expect(returnPeriods(empty, '2026-11-20')[0]).toMatchObject({ listedNote: '상장 1개월 미만' })
  })

  it('상장 기간이 그 기간과 딱 같으면 짧은 것이 아니라 상장 N개월을 붙이지 않는다', () => {
    const empty = { ...returns, oneYear: null }
    expect(returnPeriods(empty, '2025-12-10')[2]).toMatchObject({ listedNote: null, missing: true })
  })

  it('상장일이나 기준일이 없으면 값이 없는 기간은 미확인이다', () => {
    const empty = { ...returns, oneYear: null }
    expect(returnPeriods(empty, null)[2]).toMatchObject({ listedNote: null, missing: true })
    expect(returnPeriods({ ...empty, baseDate: null }, '2026-04-15')[2]).toMatchObject({
      listedNote: null,
      missing: true,
    })
  })

  it('값이 있는 기간에는 상장 N개월을 붙이지 않는다', () => {
    expect(returnPeriods(returns, '2026-04-15')[0]).toMatchObject({
      listedNote: null,
      missing: false,
    })
  })
})
