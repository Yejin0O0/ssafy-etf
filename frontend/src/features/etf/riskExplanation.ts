import { formatBaseDate } from '@/shared/format'

import type { EtfDetailRisk } from './types'

type RiskMethod = NonNullable<EtfDetailRisk['method']>

export type RiskExplanation = {
  /** 산출 방식별 설명 한 줄 (MVP-D05 보충) */
  text: string
  /** 주간 수익률이 156개보다 적어 대체 기준으로 계산했는지. 전체 형 게이지가 '대체 기준'을 붙인다 */
  isFallback: boolean
}

// Record라서 명세에 산출 방식이 늘면 type-check가 빠진 문구를 잡는다.
// 156·155·52·51개의 경계는 BE가 method로 정해 보내므로 여기서 다시 세지 않는다.
const EXPLANATION: Record<RiskMethod, RiskExplanation> = {
  STANDARD: {
    text: '최근 3년 동안 가격이 오르내린 폭을 바탕으로 계산했어요.',
    isFallback: false,
  },
  SHORT_HISTORY: {
    text: '확보된 기간의 가격 변동을 바탕으로 계산했어요.',
    isFallback: true,
  },
  ASSET_CLASS: {
    text: '가격 이력이 짧아 ETF의 자산 유형 등을 바탕으로 표시했어요.',
    isFallback: true,
  },
}

export type RiskCalcPeriod = {
  start: EtfDetailRisk['calcPeriodStart']
  end: EtfDetailRisk['calcPeriodEnd']
}

/**
 * 산출 방식별 설명. 산출 방식이 없으면 설명을 보이지 않는다 (MVP-D05 보충).
 * 주간 수익률 52~155개(SHORT_HISTORY)는 계산에 쓴 가장 오래된·가장 최근 주간 종가 날짜를 설명 뒤에 붙이고, 날짜가 하나라도 없으면 붙이지 않는다.
 */
export function riskExplanation(
  method: EtfDetailRisk['method'],
  period?: RiskCalcPeriod,
): RiskExplanation | null {
  if (method === null) return null
  const explanation = EXPLANATION[method]
  if (method !== 'SHORT_HISTORY' || !period?.start || !period.end) return explanation
  const range = `${formatBaseDate(period.start)} ~ ${formatBaseDate(period.end)}`
  return { ...explanation, text: `${explanation.text} (${range})` }
}
