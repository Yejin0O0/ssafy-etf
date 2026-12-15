import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useAuthStore } from '@/features/auth'
import { fetchInterestEtfs } from '../api/interestEtfApi'
import { interestEtfKeys } from '../api/interestEtfKeys'

/**
 * 관심 ETF 페이지 (MVP-W03). 화면은 이 합성 함수만 쓴다.
 * 화면이 보일 때마다(뒤로가기 포함) 다시 조회하고, 다시 조회한 결과가 오기 전에는 캐시에 남은 이전 목록을 그리지 않는다.
 * 상세 화면에서 찜을 해제하고 돌아왔을 때 지운 ETF가 잠깐 보이지 않게 하려는 것이다.
 */
export function useInterestEtfPage() {
  const auth = useAuthStore()
  // 상세 하트와 같은 키를 써서, 이 화면에서 받은 목록을 상세의 처음 하트 상태에도 쓴다
  const queryKey = computed(() =>
    interestEtfKeys.list({ generation: auth.generation, isLoggedIn: auth.isLoggedIn }),
  )
  const query = useQuery({
    queryKey,
    queryFn: ({ signal }) => fetchInterestEtfs(signal),
    enabled: computed(() => auth.isLoggedIn),
    refetchOnMount: 'always',
  })

  /** 이 화면에 들어온 뒤 받은 목록. 그 전에 받은 캐시는 쓰지 않는다 */
  const data = computed(() => (query.isFetchedAfterMount.value ? query.data.value : undefined))

  return {
    items: computed(() => data.value?.items ?? []),
    baseDate: computed(() => data.value?.baseDate ?? null),
    isPending: computed(() => data.value === undefined && !query.isError.value),
    isError: computed(() => data.value === undefined && query.isError.value),
    retry: () => query.refetch(),
  }
}
