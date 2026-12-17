import type { LocationQueryValue } from 'vue-router'
import { RISK_LEVEL_LABELS } from '@/shared/format'

import { ASSET_CLASS_LABEL, REGION_LABEL } from './etfRowLabels'
import type { SearchCondition, SearchConditionKey } from './types'

const SORT_LABEL: Record<Extract<SearchConditionKey, 'totalFee' | 'distributionRate'>, string> = {
  totalFee: '총보수 낮은 순',
  distributionRate: '분배율 높은 순',
}
/** 해석 조건 종류. 명세의 허용 값이라 BE에 종류가 늘면 type-check가 빠진 종류를 잡는다 */
const KEYS: Record<SearchConditionKey, true> = {
  assetClass: true,
  region: true,
  theme: true,
  riskLevel: true,
  yieldMultiple: true,
  currencyHedged: true,
  issuer: true,
  totalFee: true,
  distributionRate: true,
}
const isConditionKey = (value: string): value is SearchConditionKey => Object.hasOwn(KEYS, value)

/**
 * 해석 조건 칩의 이름 (MVP-L10 보충: 검색 중 목록 표시). 값 이름은 분류 태그 화면 표기와 같다.
 * 위험 수준 조건은 그 단계보다 안전한 ETF를 찾는다는 뜻이라 '변동 OO 이하'로 쓴다.
 * 화면 표기가 없는 코드가 오면 받은 값을 그대로 쓴다
 */
export function searchConditionLabel({ key, value }: SearchCondition): string {
  switch (key) {
    case 'totalFee':
    case 'distributionRate':
      return SORT_LABEL[key]
    case 'assetClass':
      return ASSET_CLASS_LABEL[value as keyof typeof ASSET_CLASS_LABEL] ?? value ?? ''
    case 'region':
      return REGION_LABEL[value as keyof typeof REGION_LABEL] ?? value ?? ''
    case 'riskLevel': {
      const label = RISK_LEVEL_LABELS[Number(value) - 1]
      return label ? `변동 ${label} 이하` : (value ?? '')
    }
    case 'yieldMultiple':
      return value === 'LEVERAGE' ? '레버리지' : value === 'INVERSE' ? '인버스' : (value ?? '')
    case 'currencyHedged':
      return value === 'true' ? '환헤지' : value === 'false' ? '환노출' : (value ?? '')
    default:
      return value ?? ''
  }
}

/** URL `drop`(쉼표로 이은 조건 종류)을 읽는다. 모르는 값과 중복은 버린다 */
export function parseDrop(
  value: LocationQueryValue | LocationQueryValue[] | undefined,
): SearchConditionKey[] {
  const raw = (Array.isArray(value) ? value : [value]).flatMap((v) => (v ?? '').split(','))
  return [...new Set(raw.map((v) => v.trim()).filter(isConditionKey))]
}

/** 뺀 조건을 URL `drop`으로 쓴다. 없으면 쿼리에서 뺀다 */
export function formatDrop(keys: readonly SearchConditionKey[]): string | undefined {
  return keys.length > 0 ? keys.join(',') : undefined
}
