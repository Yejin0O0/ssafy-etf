import { describe, expect, it } from 'vitest'
import { mergeEtfListPages } from './etfListPages'
import type { EtfListItem, EtfListResponse } from './types'

const item = (ticker: string, name = `테스트ETF ${ticker}`) => ({ ticker, name }) as EtfListItem
const page = (number: number, items: EtfListItem[]): EtfListResponse => ({
  items,
  baseDate: '2026-12-04',
  page: { number, size: 20, hasNext: true, totalCount: 99 },
})

describe('mergeEtfListPages', () => {
  it('받은 페이지를 순서대로 이어 붙인다', () => {
    const merged = mergeEtfListPages([
      page(0, [item('000001'), item('000002')]),
      page(1, [item('000003')]),
    ])
    expect(merged.map((etf) => etf.ticker)).toEqual(['000001', '000002', '000003'])
  })

  it('같은 종목코드가 여러 페이지에 오면 처음 것 하나만 남긴다', () => {
    const merged = mergeEtfListPages([
      page(0, [item('000001', '테스트ETF 처음'), item('000002')]),
      page(1, [item('000002', '테스트ETF 다시'), item('000001', '테스트ETF 다시'), item('000003')]),
    ])
    expect(merged.map((etf) => etf.ticker)).toEqual(['000001', '000002', '000003'])
    expect(merged[0]?.name).toBe('테스트ETF 처음')
  })

  it('받은 페이지가 없으면 빈 목록이다', () => {
    expect(mergeEtfListPages([])).toEqual([])
  })
})
