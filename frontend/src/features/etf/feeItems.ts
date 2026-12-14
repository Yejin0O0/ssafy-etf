import { MISSING, formatFeeRate, missingReasonText } from '@/shared/format'

import type { EtfDetail, EtfDetailFees } from './types'

type FeeKey = 'totalFee' | 'ter' | 'tradingCost'

/** 용어집 총보수·합성총보수·거래비용을 쉬운 말로 옮긴 ⓘ 설명 (MVP-D04) */
const FEES: { key: FeeKey; label: string; tip: string }[] = [
  {
    key: 'totalFee',
    label: '총보수',
    tip: '운용·판매·수탁·사무관리 보수를 합한 1년 비용이에요. ETF를 갖고 있는 동안 자산에서 조금씩 빠져나가요.',
  },
  {
    key: 'ter',
    label: '합성총보수(TER)',
    tip: '총보수에 기타 비용을 더한 1년 비용이에요. 총보수가 이미 들어 있어서 총보수와 더하면 안 돼요.',
  },
  {
    key: 'tradingCost',
    label: '거래비용',
    tip: 'ETF가 주식 등을 사고팔 때 드는 매매·중개 수수료예요. 보수와 따로 들어요.',
  },
]
/** 총보수만 기본으로 보이고 나머지는 펼쳐야 보인다 (MVP-D04) */
const PRIMARY: FeeKey = 'totalFee'

export type FeeItem = {
  key: FeeKey
  label: string
  tip: string
  text: string
  primary: boolean
  /** 미확인이라 '데이터 미확인' 툴팁을 붙인다 */
  missing: boolean
}

/**
 * 상세 비용 항목 (MVP-D04). 세 값은 정의가 달라 더하지 않고 각각 보여준다.
 * 값이 없으면 결측 사유(`fees.<항목>`) 문구, 사유가 없으면 미확인이다(ADR 0027).
 */
export function feeItems(
  fees: EtfDetailFees,
  missingReasons: EtfDetail['missingReasons'],
): FeeItem[] {
  return FEES.map(({ key, label, tip }) => {
    const base = { key, label, tip, primary: key === PRIMARY }
    const value = fees[key]
    if (value !== null) return { ...base, text: formatFeeRate(value), missing: false }
    const reason = missingReasons[`fees.${key}`]
    if (reason === undefined) return { ...base, text: MISSING, missing: true }
    return { ...base, text: missingReasonText(reason), missing: false }
  })
}
