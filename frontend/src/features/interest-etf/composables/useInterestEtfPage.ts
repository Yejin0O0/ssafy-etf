import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref } from 'vue'

import { useAuthStore } from '@/features/auth'
import { DEFAULT_ERROR_MESSAGE } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { deleteInterestEtf, fetchInterestEtfs } from '../api/interestEtfApi'
import { interestEtfKeys } from '../api/interestEtfKeys'
import type { InterestEtfList } from '../types'

/**
 * 관심 ETF 페이지 (MVP-W03). 화면은 이 합성 함수만 쓴다.
 * 화면이 보일 때마다(뒤로가기 포함) 다시 조회하고, 다시 조회한 결과가 오기 전에는 캐시에 남은 이전 목록을 그리지 않는다.
 * 상세 화면에서 찜을 해제하고 돌아왔을 때 지운 ETF가 잠깐 보이지 않게 하려는 것이다.
 * <ul>
 *   <li>하트를 누르면 해제 요청을 보내고 응답 전에 행을 뺀다. 되돌리기는 없다 (MVP-W02).</li>
 *   <li>해제가 실패하거나 결과가 불확실하면 진행 중인 해제가 모두 끝난 뒤 목록을 다시 조회해 서버 상태로 그리고,
 *   다시 시도 안내를 한 번 띄운다. 먼저 다시 조회하면 아직 지우는 중인 행이 다시 나타났다 사라지기 때문이다.</li>
 * </ul>
 */
export function useInterestEtfPage() {
  const auth = useAuthStore()
  const queryClient = useQueryClient()
  const toast = useToast()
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

  /** 이 화면에서 해제를 눌러 뺀 종목. 다시 조회해 서버 상태로 맞출 때까지 숨긴다 */
  const removed = ref(new Set<string>())
  let sending = 0
  let failed = false

  async function remove(ticker: string) {
    removed.value = new Set(removed.value).add(ticker)
    sending += 1
    try {
      await deleteInterestEtf(ticker, { memberAuthGeneration: auth.generation })
      // 상세 하트도 같은 목록을 보므로 지운 종목을 캐시에서도 뺀다
      queryClient.setQueryData<InterestEtfList>(
        queryKey.value,
        (old) => old && { ...old, items: old.items.filter((item) => item.ticker !== ticker) },
      )
    } catch {
      failed = true
    } finally {
      sending -= 1
    }
    if (sending > 0 || !failed) return
    failed = false
    toast.show(DEFAULT_ERROR_MESSAGE)
    await query.refetch()
    removed.value = new Set()
  }

  return {
    items: computed(() =>
      (data.value?.items ?? []).filter((item) => !removed.value.has(item.ticker)),
    ),
    remove,
    baseDate: computed(() => data.value?.baseDate ?? null),
    isPending: computed(() => data.value === undefined && !query.isError.value),
    isError: computed(() => data.value === undefined && query.isError.value),
    retry: () => query.refetch(),
  }
}
