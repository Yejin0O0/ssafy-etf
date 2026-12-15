import { useQuery, type QueryClient } from '@tanstack/vue-query'
import { computed } from 'vue'

import { useAuthStore } from '@/features/auth'
import { fetchInterestEtfs } from './interestEtfApi'
import { noteListFetchStart, noteListResponse } from './listFetchSeq'
import { interestEtfKeys } from './interestEtfKeys'

/**
 * 관심 목록 조회 함수. 같은 조회 키를 쓰는 화면(상세 하트, 관심 ETF 페이지)은 모두 이 함수로 받아,
 * 하트가 응답의 시작 번호로 서버 상태를 가를 수 있게 한다
 */
export async function fetchInterestEtfListWithSeq({
  signal,
  client,
}: {
  signal: AbortSignal
  client: QueryClient
}) {
  const seq = noteListFetchStart(client)
  const list = await fetchInterestEtfs(signal)
  noteListResponse(list, seq)
  return list
}

/**
 * 내 관심 ETF 목록 조회 (MVP-W03). 비회원이면 부르지 않는다.
 * 로그인 상태가 바뀌면 키가 바뀌어 그 계정의 목록을 새로 읽는다 (MVP-A03 인증 뒤 회원 상태 다시 조회)
 */
export function useInterestEtfs(options: { refetchOnMount?: 'always' } = {}) {
  const auth = useAuthStore()
  const queryKey = computed(() =>
    interestEtfKeys.list({ generation: auth.generation, isLoggedIn: auth.isLoggedIn }),
  )
  const query = useQuery({
    queryKey,
    queryFn: fetchInterestEtfListWithSeq,
    // 응답마다 새 목록 객체로 둔다. 하트가 받은 응답을 시각(같은 밀리초일 수 있다)이 아니라 객체와 시작 번호로 알아보게 한다
    structuralSharing: false,
    enabled: computed(() => auth.isLoggedIn),
    // 관심 ETF 페이지는 보일 때마다 다시 조회한다 (MVP-W03)
    ...(options.refetchOnMount ? { refetchOnMount: options.refetchOnMount } : {}),
  })
  return { query, queryKey }
}
