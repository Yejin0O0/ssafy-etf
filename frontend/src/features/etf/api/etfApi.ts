import { apiPath, http } from '@/shared/api'
import type { EtfListResponse, EtfListSort, HomeEtfIndexResponse } from '../types'

/** 일반 목록 한 번에 불러오는 개수 (MVP-L02, ADR 0013) */
export const ETF_LIST_SIZE = 20

export type EtfListPageParams = {
  page: number
  size: number
  sort: EtfListSort
  /** 첫 페이지 응답의 기준일. 두 번째 페이지부터 보낸다 (API 규약 기준일 확인) */
  baseDate?: string
}

export async function fetchEtfList(
  { page, size, sort, baseDate }: EtfListPageParams,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  const params = baseDate ? { page, size, sort, baseDate } : { page, size, sort }
  return (await http.get(apiPath('get', '/api/v1/etfs'), { params, signal })).data
}

/** 오늘의 INDEX 세트 6장 (MVP-H02, ADR 0034) */
export async function fetchHomeEtfIndex(signal?: AbortSignal): Promise<HomeEtfIndexResponse> {
  return (await http.get(apiPath('get', '/api/v1/home/etf-index'), { signal })).data
}
