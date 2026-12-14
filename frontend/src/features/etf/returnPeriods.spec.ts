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
const NOT_APPLICABLE = 'NOT_APPLICABLE' as const

describe('returnPeriods', () => {
  it('1개월·3개월·1년·2년 순서이고 1년만 강조한다', () => {
    const periods = returnPeriods(returns, '2020-01-02', {})
    expect(periods.map((p) => p.label)).toEqual(['1개월', '3개월', '1년', '2년'])
    expect(periods.map((p) => p.emphasized)).toEqual([false, false, true, false])
  })

  it('수익률을 부호 붙은 퍼센트로 표시한다', () => {
    expect(
      returnPeriods(returns, '2020-01-02', {})
        .map((p) => p.text)
        .slice(0, 3),
    ).toEqual(['+1.23%', '−0.45%', '+12.00%'])
  })

  it('값이 없고 결측 사유가 없는 기간은 -와 미확인 툴팁이다', () => {
    expect(returnPeriods(returns, '2026-04-15', {})[3]).toMatchObject({
      text: '-',
      listedNote: null,
      missing: true,
    })
  })

  it('해당 없음(상장 기간이 더 짧음)이면 -와 상장 N개월을 함께 보여주고 미확인으로 보지 않는다', () => {
    const empty = { ...returns, oneYear: null, twoYear: null }
    const reasons = { 'returns.oneYear': NOT_APPLICABLE, 'returns.twoYear': NOT_APPLICABLE }
    const [, , oneYear, twoYear] = returnPeriods(empty, '2026-04-15', reasons)
    expect(oneYear).toMatchObject({ text: '-', listedNote: '상장 7개월', missing: false })
    expect(twoYear).toMatchObject({ text: '-', listedNote: '상장 7개월', missing: false })
  })

  it('상장한 지 한 달이 안 됐으면 상장 1개월 미만으로 표시한다', () => {
    const empty = { ...returns, oneMonth: null }
    expect(
      returnPeriods(empty, '2026-11-20', { 'returns.oneMonth': NOT_APPLICABLE })[0],
    ).toMatchObject({ listedNote: '상장 1개월 미만' })
  })

  it('월말 상장은 짧은 달의 마지막 날을 한 달로 센다', () => {
    const empty = { ...returns, threeMonth: null, baseDate: '2026-02-28' }
    expect(
      returnPeriods(empty, '2026-01-31', { 'returns.threeMonth': NOT_APPLICABLE })[1],
    ).toMatchObject({ listedNote: '상장 1개월' })
  })

  it('다른 결측 사유는 사유 문구로 보여준다', () => {
    const empty = { ...returns, oneYear: null }
    expect(returnPeriods(empty, '2020-01-02', { 'returns.oneYear': 'CHECKING' })[2]).toMatchObject({
      text: '확인 중',
      listedNote: null,
      missing: false,
    })
  })

  it('값이 있는 기간에는 상장 N개월을 붙이지 않는다', () => {
    expect(returnPeriods(returns, '2026-04-15', {})[0]).toMatchObject({
      listedNote: null,
      missing: false,
    })
  })
})
