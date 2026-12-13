import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { ApiError } from '@/shared/api'
import { fetchTestResultEtfCandidates } from './recommendationApi'
import { recommendationKeys } from './recommendationKeys'
import type { TestResultCandidatesInput } from '../types'

/**
 * 테스트 결과 페이지의 유형 기반 후보 (MVP-T05). 회원·비회원 모두 화면에 보이는 결과의 세 값으로 부른다.
 * 회원이어도 계정 결과를 다시 읽지 않는다. 다른 탭에서 새로 제출했으면 계정 결과가 화면의 결과와 다를 수 있기 때문이다.
 * 서버가 값을 받지 않으면(허용 값이 바뀐 옛 결과 등) 다시 불러도 같으므로 후보가 없는 것으로 보고 영역을 숨긴다.
 */
export function useTestResultEtfCandidates(
  result: MaybeRefOrGetter<TestResultCandidatesInput | null | undefined>,
) {
  const input = computed(() => {
    const value = toValue(result)
    return value
      ? {
          profileType: value.profileType,
          investmentPeriod: value.investmentPeriod,
          interestTopic: value.interestTopic,
        }
      : null
  })
  const query = useQuery({
    queryKey: computed(() => recommendationKeys.testResultCandidates(input.value)),
    enabled: computed(() => input.value !== null),
    queryFn: async ({ signal }) => {
      try {
        return (await fetchTestResultEtfCandidates(input.value!, signal)).items
      } catch (error) {
        if (error instanceof ApiError && error.code === 'INVALID_INPUT') return []
        throw error
      }
    },
    refetchOnWindowFocus: false,
  })
  // 받아 둔 후보가 있으면 다시 읽기에 실패해도 그대로 보여 준다. 실패 뒤 다시 시도하는 동안에는 뼈대를 보여 준다
  const failed = computed(() => query.isError.value && query.data.value === undefined)
  return {
    items: computed(() => query.data.value ?? null),
    isPending: computed(
      () =>
        input.value !== null && (query.isPending.value || (failed.value && query.isFetching.value)),
    ),
    isError: computed(() => failed.value && !query.isFetching.value),
    retry: () => query.refetch(),
  }
}
