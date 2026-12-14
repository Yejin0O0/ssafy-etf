import type { components, operations } from '@/shared/api/schema'

export type EtfListItem = components['schemas']['EtfListItem']
export type EtfListResponse = components['schemas']['EtfListResponse']
/** 일반 목록 정렬 값(`필드,방향`). 명세의 허용 값이라 BE에 정렬이 늘면 type-check가 빠진 라벨을 잡는다 (MVP-L08) */
export type EtfListSort = NonNullable<
  NonNullable<operations['listEtfs']['parameters']['query']>['sort']
>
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
export type EtfDetail = components['schemas']['EtfDetailResponse']
export type EtfDetailPrice = components['schemas']['EtfDetailPrice']
export type EtfDetailReturns = components['schemas']['EtfDetailReturns']
export type EtfDetailFees = components['schemas']['EtfDetailFees']
export type EtfDetailHoldings = components['schemas']['EtfDetailHoldings']
export type EtfDetailHolding = components['schemas']['EtfDetailHolding']
export type EtfDetailDistributions = components['schemas']['EtfDetailDistributions']
export type EtfDistributionPayment = components['schemas']['EtfDistributionPayment']
export type EtfDetailRisk = components['schemas']['EtfDetailRisk']
