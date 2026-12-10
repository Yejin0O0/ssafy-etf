import { apiPath, http } from '@/shared/api'
import type { operations } from '@/shared/api/schema'
import type { EtfListResponse, HomeEtfIndexResponse } from '../types'

/** 일반 목록 한 번에 불러오는 개수 (MVP-L02, ADR 0013) */
export const ETF_LIST_SIZE = 20

type EtfListQuery = NonNullable<operations['listEtfs']['parameters']['query']>
export type EtfListPageParams = EtfListQuery &
  Required<Pick<EtfListQuery, 'page' | 'size' | 'sort'>>

export async function fetchEtfList(
  { page, size, sort, baseDate, q }: EtfListPageParams,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  const params = {
    page,
    size,
    sort,
    ...(baseDate ? { baseDate } : {}),
    ...(q !== undefined ? { q } : {}),
  }
  return (await http.get(apiPath('get', '/api/v1/etfs'), { params, signal })).data
}

/** 오늘의 INDEX 세트 6장 (MVP-H02, ADR 0034) */
export async function fetchHomeEtfIndex(signal?: AbortSignal): Promise<HomeEtfIndexResponse> {
  return (await http.get(apiPath('get', '/api/v1/home/etf-index'), { signal })).data
}
