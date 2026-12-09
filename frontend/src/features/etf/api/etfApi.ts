import { apiPath, http } from '@/shared/api'
import type { EtfListResponse, EtfListSort } from '../types'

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
