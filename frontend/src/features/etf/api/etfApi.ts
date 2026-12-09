import { apiPath, http } from '@/shared/api'
import type { EtfListResponse, HomeEtfIndexResponse } from '../types'

/** 일반 목록 한 번에 불러오는 개수 (MVP-L02, ADR 0013) */
export const ETF_LIST_SIZE = 20
/** 기본 정렬: 순자산총액순 (MVP-L01). 정렬 선택은 MVP-L08에서 늘린다 */
export const ETF_LIST_DEFAULT_SORT = 'netAssets,desc'

export async function fetchEtfList(
  page: number,
  size: number,
  sort: string,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  return (await http.get(apiPath('get', '/api/v1/etfs'), { params: { page, size, sort }, signal }))
    .data
}

/** 오늘의 INDEX 세트 6장 (MVP-H02, ADR 0034) */
export async function fetchHomeEtfIndex(signal?: AbortSignal): Promise<HomeEtfIndexResponse> {
  return (await http.get(apiPath('get', '/api/v1/home/etf-index'), { signal })).data
}
