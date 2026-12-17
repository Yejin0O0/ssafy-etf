import { apiPath, http } from '@/shared/api'
import type { operations } from '@/shared/api/schema'
import type {
  EtfCompareCandidates,
  EtfDetail,
  EtfListResponse,
  HomeEtfIndexResponse,
} from '../types'

/** 일반 목록 한 번에 불러오는 개수 (MVP-L02, ADR 0013) */
export const ETF_LIST_SIZE = 20

type EtfListQuery = NonNullable<operations['listEtfs']['parameters']['query']>
export type EtfListPageParams = EtfListQuery &
  Required<Pick<EtfListQuery, 'page' | 'size' | 'sort'>>

/**
 * 일반 목록 한 페이지. 자연어 검색의 뺀 조건(`drop`)은 쉼표로 이어 한 값으로 보낸다(MVP-L10).
 * 같은 검색어의 후속 요청이면 이전 응답의 `interpretationKey`를 함께 보낸다
 */
export async function fetchEtfList(
  { page, size, sort, baseDate, q, drop, interpretationKey }: EtfListPageParams,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  const params = {
    page,
    size,
    sort,
    ...(baseDate ? { baseDate } : {}),
    ...(q !== undefined ? { q } : {}),
    ...(q !== undefined && drop?.length ? { drop: drop.join(',') } : {}),
    ...(q !== undefined && interpretationKey ? { interpretationKey } : {}),
  }
  return (await http.get(apiPath('get', '/api/v1/etfs'), { params, signal })).data
}

/**
 * 검색 드롭다운 후보 (MVP-S01). 종목 검색만 하고 자연어 검색(GMS)을 하지 않는 전용 API다(MVP-L10, ADR 0036).
 * 서버가 관련도순 최대 5개를 준다
 */
export async function fetchEtfSearchSuggestions(
  q: string,
  signal?: AbortSignal,
): Promise<EtfListResponse> {
  return (
    await http.get(apiPath('get', '/api/v1/etfs/search-suggestions'), { params: { q }, signal })
  ).data
}

/** 오늘의 INDEX 세트 6장 (MVP-H02, ADR 0034) */
export async function fetchHomeEtfIndex(signal?: AbortSignal): Promise<HomeEtfIndexResponse> {
  return (await http.get(apiPath('get', '/api/v1/home/etf-index'), { signal })).data
}

/** ETF 상세의 공개 데이터 (MVP-D01·D02·D07). 회원별 데이터(관심 ETF·평가)는 따로 조회한다 */
export async function fetchEtfDetail(ticker: string, signal?: AbortSignal): Promise<EtfDetail> {
  return (await http.get(apiPath('get', '/api/v1/etfs/{ticker}', { ticker }), { signal })).data
}

/** 비교 후보 ETF 두 목록 (CMP-03). 상장폐지·추종 배수 미확인 기준이면 둘 다 빈 목록이다 */
export async function fetchEtfCompareCandidates(
  ticker: string,
  signal?: AbortSignal,
): Promise<EtfCompareCandidates> {
  return (
    await http.get(apiPath('get', '/api/v1/etfs/{ticker}/compare-candidates', { ticker }), {
      signal,
    })
  ).data
}
