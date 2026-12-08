import { MISSING } from '@/shared/format'

const STOCK = '주식'

/**
 * 목록 행의 분류 태그 (MVP-L01 보충). 자산 유형 1개이고, 주식이면 투자 지역을 함께 쓴다.
 * 결측은 분류 규칙을 따른다: 자산 유형이 없으면 `-`, 주식인데 투자 지역이 없으면 그 자리만 `-`.
 */
export function etfClassTag(assetClass: string | null, region: string | null): string {
  if (assetClass === null) return MISSING
  if (assetClass !== STOCK) return assetClass
  return `${assetClass}·${region ?? MISSING}`
}

export type LeverageBadge = '레버리지' | '인버스'

/**
 * 레버리지·인버스 배지 (용어집). 추종 배수가 음수면 인버스, 1보다 크면 레버리지다.
 * 추종 배수가 없으면 배지를 붙이지 않는다(분류 규칙 결측 처리).
 */
export function etfLeverageBadge(yieldMultiple: number | null): LeverageBadge | null {
  if (yieldMultiple === null) return null
  if (yieldMultiple < 0) return '인버스'
  if (yieldMultiple > 1) return '레버리지'
  return null
}
