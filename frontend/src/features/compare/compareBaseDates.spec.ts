import { describe, expect, it } from 'vitest'

import { compareBaseDates } from './compareBaseDates'

describe('compareBaseDates (CMP-02 보충: 기준일과 결측)', () => {
  it('두 ETF의 날짜가 같으면 항목 이름 쪽에 한 번만 둔다', () => {
    expect(compareBaseDates(['2026-12-10', '2026-12-10'])).toEqual({
      shared: '2026.12.10 기준',
      perColumn: [null, null],
    })
  })

  it('날짜가 다르면 각 값 옆에 둔다', () => {
    expect(compareBaseDates(['2026-12-10', '2026-11-30'])).toEqual({
      shared: null,
      perColumn: ['2026.12.10 기준', '2026.11.30 기준'],
    })
  })

  it('한쪽만 날짜가 있으면 다른 것으로 보고 있는 쪽 값 옆에만 둔다', () => {
    expect(compareBaseDates(['2026-12-10', null])).toEqual({
      shared: null,
      perColumn: ['2026.12.10 기준', null],
    })
  })

  it('ETF가 하나면 항목 이름 쪽에 둔다', () => {
    expect(compareBaseDates(['2026-12-10'])).toEqual({
      shared: '2026.12.10 기준',
      perColumn: [null],
    })
  })

  it('날짜가 하나도 없으면 아무 데도 두지 않는다', () => {
    expect(compareBaseDates([null, null])).toEqual({ shared: null, perColumn: [null, null] })
  })
})
