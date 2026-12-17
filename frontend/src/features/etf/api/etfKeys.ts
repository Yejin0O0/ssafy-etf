import type { EtfListSort } from '../types'

export const etfKeys = {
  all: ['etf'] as const,
  lists: () => [...etfKeys.all, 'list'] as const,
  // 자연어 검색에서 뺀 조건(drop)마다 따로 둔다 (MVP-L10)
  list: (sort: EtfListSort, size: number, q?: string, drop: readonly string[] = []) =>
    [...etfKeys.lists(), { sort, size, q: q ?? null, drop: q ? [...drop] : [] }] as const,
  // 검색 드롭다운. 일반 목록 캐시와 섞이지 않게 따로 둔다 (MVP-S01)
  searchSuggestions: (q: string) => [...etfKeys.all, 'search-suggestions', q] as const,
  detail: (ticker: string) => [...etfKeys.all, 'detail', ticker] as const,
  compareCandidates: (ticker: string) => [...etfKeys.all, 'compare-candidates', ticker] as const,
  // 홈 캐러셀은 날짜 없이 고정 키 하나만 쓴다. 단말 시계로 오늘을 계산해 넣지 않는다 (ADR 0034)
  homeIndex: () => ['home-index'] as const,
}
