import { MISSING, formatBaseDate } from '@/shared/format'

import type { EtfDetailPrice } from './types'

export type PriceLabel = {
  /** 종가 옆 날짜. 장중 현재가가 아닌 확정 종가라 기준일을 함께 쓴다 (MVP-D02) */
  dateText: string
  stale: boolean
  changeRate: number | null
  delayed: boolean
}

/**
 * 상세 가격 영역의 표시 (MVP-D02·D07). 종가 미갱신이면 'M월 D일 종가'와 배지를 붙이고 등락률을 비우며, '지연' 대신 이 표시만 한다.
 * 서버도 같은 규칙으로 보내지만 화면에서 한 번 더 지킨다.
 */
export function priceLabel(price: EtfDetailPrice): PriceLabel {
  if (price.baseDate === null) {
    return { dateText: MISSING, stale: price.stale, changeRate: null, delayed: false }
  }
  if (price.stale) {
    const date = formatBaseDate(price.baseDate, { style: 'short' })
    return { dateText: `${date} 종가`, stale: true, changeRate: null, delayed: false }
  }
  return {
    dateText: `${formatBaseDate(price.baseDate)} 종가`,
    stale: false,
    changeRate: price.changeRate,
    delayed: price.delayed,
  }
}
