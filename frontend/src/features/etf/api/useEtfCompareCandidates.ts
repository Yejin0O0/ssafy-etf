import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'

import { fetchEtfCompareCandidates } from './etfApi'
import { etfKeys } from './etfKeys'

/**
 * 상세 화면의 비교 후보 ETF (CMP-03). 공개 데이터라 로그인 상태와 상관없이 같은 캐시를 쓴다.
 * 상장폐지 ETF 상세에는 영역이 없으므로 `enabled`를 꺼서 부르지 않는다.
 */
export function useEtfCompareCandidates(
  ticker: MaybeRefOrGetter<string>,
  enabled: MaybeRefOrGetter<boolean> = true,
) {
  return useQuery({
    queryKey: computed(() => etfKeys.compareCandidates(toValue(ticker))),
    queryFn: ({ signal }) => fetchEtfCompareCandidates(toValue(ticker), signal),
    enabled: computed(() => toValue(enabled) && toValue(ticker) !== ''),
  })
}
