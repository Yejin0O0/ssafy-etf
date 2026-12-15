import type { components } from '@/shared/api/schema'

/** 관심 ETF 목록 응답 (MVP-W03). 상세 화면 하트는 이 목록에 종목이 있는지로 처음 상태를 정한다 */
export type InterestEtfList = components['schemas']['InterestEtfListResponse']

/** 관심 ETF 목록의 한 행 (MVP-W03) */
export type InterestEtfItem = components['schemas']['InterestEtfListItem']
