import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'

import { useAuthStore } from '@/features/auth'
import { fetchEtfRating } from './evaluationApi'
import { evaluationKeys } from './evaluationKeys'

/**
 * ETF 평가 결과 조회 (MVP-D09). 내 평가가 섞여 있어 공개 상세(useEtfDetail)와 따로 조회하고,
 * 로그인 상태가 바뀌면 키가 바뀌어 이전 상태의 결과를 쓰지 않는다. enabled가 false면(상장폐지 등) 부르지 않는다.
 */
export function useEtfRating(
  ticker: MaybeRefOrGetter<string>,
  enabled: MaybeRefOrGetter<boolean> = true,
) {
  const auth = useAuthStore()
  const queryKey = computed(() =>
    evaluationKeys.rating(toValue(ticker), {
      generation: auth.generation,
      isLoggedIn: auth.isLoggedIn,
    }),
  )
  const query = useQuery({
    queryKey,
    queryFn: ({ signal }) => fetchEtfRating(toValue(ticker), signal),
    enabled: computed(() => toValue(ticker) !== '' && toValue(enabled)),
  })
  return { query, queryKey }
}
