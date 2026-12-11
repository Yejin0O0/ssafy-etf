import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { isBlankSearch } from '@/shared/format'
import { fetchEtfList } from './etfApi'
import { etfKeys } from './etfKeys'

/** 드롭다운에 보이는 후보 수 (MVP-S01) */
export const ETF_SEARCH_SUGGESTION_SIZE = 5

/**
 * 검색 드롭다운 후보 (MVP-S01). 일반 목록 API를 관련도순 첫 페이지 5개로 조회한다.
 * 입력마다 기다리지 않고 바로 요청한다. 검색어마다 쿼리 키가 달라 이전 요청은 관찰자가 떠나며 취소되고,
 * 늦게 온 이전 응답은 이전 키에만 들어가 현재 드롭다운을 덮지 않는다.
 * 정규화하면 빈 검색어면 조회하지 않는다. 실패해도 다시 시도하지 않는다(입력이 바뀌면 다시 조회한다).
 */
export function useEtfSearchSuggestions(term: MaybeRefOrGetter<string>) {
  const q = computed(() => toValue(term).trim())
  return useQuery({
    queryKey: computed(() => etfKeys.searchSuggestions(q.value)),
    queryFn: ({ signal }) =>
      fetchEtfList(
        { q: q.value, sort: 'relevance', page: 0, size: ETF_SEARCH_SUGGESTION_SIZE },
        signal,
      ),
    enabled: computed(() => !isBlankSearch(q.value)),
    retry: false,
    // 드롭다운은 그때그때 조회한다. 탭에 돌아오거나 다시 연결돼도 다시 조회하지 않는다
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
}
