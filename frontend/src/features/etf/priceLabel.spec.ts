import { describe, expect, it } from 'vitest'

import { priceLabel } from './priceLabel'
import type { EtfDetailPrice } from './types'

const price: EtfDetailPrice = {
  closePrice: 10000,
  changeRate: 0.0123,
  netAssets: 500_000_000,
  stale: false,
  baseDate: '2026-12-10',
  source: 'KRX',
  delayed: false,
}

describe('priceLabel', () => {
  it('정상 종가는 가격 기준일과 등락률을 보여준다', () => {
    expect(priceLabel(price)).toEqual({
      dateText: '2026.12.10 종가',
      stale: false,
      changeRate: 0.0123,
      delayed: false,
    })
  })

  it('종가 미갱신이면 M월 D일 종가와 배지를 붙이고 등락률을 비운다', () => {
    expect(priceLabel({ ...price, stale: true, baseDate: '2026-12-07' })).toMatchObject({
      dateText: '12월 7일 종가',
      stale: true,
      changeRate: null,
    })
  })

  it('종가 미갱신이면 지연을 붙이지 않는다', () => {
    expect(priceLabel({ ...price, stale: true, delayed: true }).delayed).toBe(false)
  })

  it('공개가 늦으면 지연을 붙인다', () => {
    expect(priceLabel({ ...price, delayed: true }).delayed).toBe(true)
  })

  it('가격 기준일이 없으면 날짜 자리는 미확인(-)이다', () => {
    expect(priceLabel({ ...price, closePrice: null, baseDate: null }).dateText).toBe('-')
  })
})
