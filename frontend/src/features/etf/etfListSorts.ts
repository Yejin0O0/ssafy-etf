import type { EtfListSort } from './types'

/** 정렬 선택에 보이는 화면 라벨과 한 줄 설명 */
export type EtfListSortOption = { value: EtfListSort; label: string; description: string }

/** 기본 정렬: 순자산총액순 (MVP-L01) */
export const ETF_LIST_DEFAULT_SORT: EtfListSort = 'netAssets,desc'

/** 검색어가 있을 때만 쓰는 관련도순. 정렬 선택에는 검색 중 목록(MVP-S02)을 만들 때 넣는다 */
type SearchOnlySort = 'relevance'

// 화면 라벨·설명은 용어집(순자산총액순·총보수 낮은 순·등락률 높은 순·거래대금순)을 따른다.
// Record라서 명세에 정렬 값이 늘면 type-check가 빠진 문구를 잡는다
const SORT_TEXT: Record<Exclude<EtfListSort, SearchOnlySort>, Omit<EtfListSortOption, 'value'>> = {
  'netAssets,desc': { label: '투자금 많은 순', description: '사람들이 많이 투자한 ETF부터' },
  'totalFee,asc': { label: '수수료 싼 순', description: '1년 동안 떼는 비용이 적은 ETF부터' },
  'changeRate,desc': {
    label: '최근 많이 오른 순',
    description: '직전 거래일보다 많이 오른 ETF부터',
  },
  'tradeValue,desc': { label: '거래 많은 순', description: '최근 거래일에 많이 사고판 ETF부터' },
}

/** 일반 목록 정렬 네 가지, 화면에 놓는 순서 (MVP-L08) */
export const ETF_LIST_SORTS: EtfListSortOption[] = (
  ['netAssets,desc', 'totalFee,asc', 'changeRate,desc', 'tradeValue,desc'] as const
).map((value) => ({ value, ...SORT_TEXT[value] }))

/** URL 쿼리 `sort`를 정렬 값으로 읽는다. 없거나 지원하지 않는 값이면 기본 정렬이다 (화면 주소 `/etfs?sort=…`) */
export function parseEtfListSort(query: unknown): EtfListSort {
  return typeof query === 'string' && Object.hasOwn(SORT_TEXT, query)
    ? (query as EtfListSort)
    : ETF_LIST_DEFAULT_SORT
}
