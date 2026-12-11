import { computed, toValue, type MaybeRef } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { fetchRiskProfileQuestions } from './riskProfileApi'
import { riskProfileKeys } from './riskProfileKeys'

/**
 * 한 시도의 문항 (MVP-T02). 받은 순서 그대로 쓰고 같은 시도 안에서는 다시 조회하지 않는다.
 * 시도 ID가 없으면(시작 전) 조회하지 않는다
 */
export function useRiskProfileQuestions(attemptId: MaybeRef<string | null>) {
  return useQuery({
    queryKey: computed(() => riskProfileKeys.questions(toValue(attemptId))),
    queryFn: ({ signal }) => fetchRiskProfileQuestions(signal),
    enabled: computed(() => toValue(attemptId) !== null),
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
}
