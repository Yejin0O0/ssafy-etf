import { apiPath, http } from '@/shared/api'
import type { EtfListResponse, EtfListSort, HomeEtfIndexResponse } from '../types'

/** 일반 목록 한 번에 불러오는 개수 (MVP-L02, ADR 0013) */
export const ETF_LIST_SIZE = 20

export async function fetchEtfList(
  page: number,
  size: number,
  sort: EtfListSort,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  return (await http.get(apiPath('get', '/api/v1/etfs'), { params: { page, size, sort }, signal }))
    .data
}

/** 오늘의 INDEX 세트 6장 (MVP-H02, ADR 0034) */
export async function fetchHomeEtfIndex(signal?: AbortSignal): Promise<HomeEtfIndexResponse> {
  return (await http.get(apiPath('get', '/api/v1/home/etf-index'), { signal })).data
}
