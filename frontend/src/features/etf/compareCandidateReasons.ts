import { formatFeeRate, objectParticle } from '@/shared/format'

import type { HoldingOverlapCandidate, SameIndexCandidate } from './types'

/**
 * 같은 지수 ETF 행의 이유 문구. 조사 '을/를'은 지수명 끝소리에 맞추고, 총보수가 없으면 앞 문장만 쓴다
 * (CMP-03 보충: 같은 지수 ETF)
 */
export function sameIndexReason({
  indexName,
  totalFee,
}: Pick<SameIndexCandidate, 'indexName' | 'totalFee'>): string {
  const lead = `같은 ${indexName}${objectParticle(indexName)} 따라요`
  return totalFee === null ? lead : `${lead} · 총보수 ${formatFeeRate(totalFee)}`
}

/**
 * 주요 종목 겹침 ETF 행의 이유 문구 (CMP-03 보충: 주요 종목 겹침 ETF).
 * 겹친 개수는 늘 3개 이상이고 종목명은 0~2개라 종목명이 있으면 늘 '외'가 붙는다. 이름 있는 종목이 없으면 앞 문장만 쓴다.
 */
export function holdingOverlapReason({
  overlapCount,
  overlapNames,
}: Pick<HoldingOverlapCandidate, 'overlapCount' | 'overlapNames'>): string {
  const lead = `상위 10개 중 ${overlapCount}개가 같아요`
  return overlapNames.length === 0 ? lead : `${lead} · ${overlapNames.join(', ')} 외`
}

/** [비교하기]가 가는 비교 화면 주소. 기준 ETF가 첫 번째 열이다 (CMP-03, CMP-01 주소 규칙) */
export function compareCandidatePath(baseTicker: string, targetTicker: string): string {
  return `/compare?codes=${baseTicker},${targetTicker}`
}
