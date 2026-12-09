import type { components } from '@/shared/api/schema'

export type EtfListItem = components['schemas']['EtfListItem']
export type EtfListResponse = components['schemas']['EtfListResponse']
export type HomeEtfIndexItem = components['schemas']['HomeEtfIndexItem']
export type HomeEtfIndexResponse = components['schemas']['HomeEtfIndexResponse']
export type HomeIndex = HomeEtfIndexItem['homeIndex']

/**
 * 목록 행이 쓰는 값 (MVP-L01 보충). 일반 목록·관심 ETF 목록 행이 같은 이름·모양으로 내려준다.
 * 관심 ETF 목록 행(InterestEtfListItem)도 이 타입에 그대로 들어간다.
 */
export type EtfRowValues = Pick<
  EtfListItem,
  | 'ticker'
  | 'name'
  | 'assetClass'
  | 'region'
  | 'yieldMultiple'
  | 'riskLevel'
  | 'totalFee'
  | 'netAssets'
  | 'closePrice'
  | 'changeRate'
  | 'stale'
  | 'missingReasons'
>
