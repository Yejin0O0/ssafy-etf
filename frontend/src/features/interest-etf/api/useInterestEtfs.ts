import { useQuery } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useAuthStore } from '@/features/auth'
import { fetchInterestEtfs } from './interestEtfApi'
import { noteListFetchStart } from './listFetchSeq'
import { interestEtfKeys } from './interestEtfKeys'

/**
 * 내 관심 ETF 목록 조회 (MVP-W03). 비회원이면 부르지 않는다.
 * 로그인 상태가 바뀌면 키가 바뀌어 그 계정의 목록을 새로 읽는다 (MVP-A03 인증 뒤 회원 상태 다시 조회)
 */
export function useInterestEtfs() {
  const auth = useAuthStore()
  const queryKey = computed(() =>
    interestEtfKeys.list({ generation: auth.generation, isLoggedIn: auth.isLoggedIn }),
  )
  const query = useQuery({
    queryKey,
    queryFn: ({ signal, client }) => {
      noteListFetchStart(client)
      return fetchInterestEtfs(signal)
    },
    enabled: computed(() => auth.isLoggedIn),
  })
  return { query, queryKey }
}
