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
/** 비교 후보 ETF 두 목록. 각 최대 3개이고 BE가 정한 순서 그대로 보인다 (CMP-03) */
export type EtfCompareCandidates = components['schemas']['EtfCompareCandidatesResponse']
export type SameIndexCandidate = components['schemas']['SameIndexCandidate']
export type HoldingOverlapCandidate = components['schemas']['HoldingOverlapCandidate']
/** 자연어 검색의 해석 (MVP-L10). 종목 검색이거나 검색어가 없으면 응답에 없다 */
export type SearchInterpretation = components['schemas']['SearchInterpretationResponse']
/** 해석 조건 하나. 칩 ✕로 뺄 때는 종류(`key`)를 URL `drop`으로 보낸다 */
export type SearchCondition = components['schemas']['SearchCondition']
export type SearchConditionKey = SearchCondition['key']
