import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch } from 'vue'

import { useAuthStore } from '@/features/auth'
import { DEFAULT_ERROR_MESSAGE } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { deleteInterestEtf } from '../api/interestEtfApi'
import { fetchInterestEtfListWithSeq } from '../api/useInterestEtfs'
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
    // 상세 하트와 같은 조회 함수·설정을 써서, 이 화면에서 받은 목록도 하트가 서버 상태로 쓴다
    queryFn: fetchInterestEtfListWithSeq,
    structuralSharing: false,
    enabled: computed(() => auth.isLoggedIn),
    refetchOnMount: 'always',
  })

  // 이 화면에 들어온 뒤(또는 계정이 바뀐 뒤) 조회에 성공했는지는 캐시의 데이터 갱신 횟수로 가른다.
  // isFetchedAfterMount는 조회가 실패해도 true가 되어, 다시 들어와 실패하면 캐시의 이전 목록이 보이기 때문이다
  const baseline = ref(0)
  watch(
    queryKey,
    (key) => {
      baseline.value = queryClient.getQueryState(key)?.dataUpdateCount ?? 0
    },
    { immediate: true, flush: 'sync' },
  )
  const fetchedHere = computed(() => {
    void query.dataUpdatedAt.value
    return (queryClient.getQueryState(queryKey.value)?.dataUpdateCount ?? 0) > baseline.value
  })

  /** 이 화면에 들어온 뒤 받은 목록. 그 전에 받은 캐시는 쓰지 않는다 */
  const data = computed(() => (fetchedHere.value ? query.data.value : undefined))

  // 들어오기 전에 남은 실패 상태는 다시 조회하는 동안 오류로 보이지 않는다
  const isError = computed(
    () =>
      data.value === undefined &&
      query.isError.value &&
      (query.isFetchedAfterMount.value || !query.isFetching.value),
  )

  // 해제 상태는 인증 세대(로그인한 계정)마다 따로 둔다. 같은 화면에서 계정을 바꿔도 이전 계정에서 숨긴 종목이
  // 새 계정의 목록에서 빠지지 않고, 이전 계정의 늦은 응답이 새 계정의 진행 중 해제를 끝난 것으로 만들지 않는다

  /** 이 화면에서 해제를 눌러 뺀 종목. 다시 조회해 서버 상태로 맞출 때까지 숨긴다 */
  const removed = ref({ generation: auth.generation, tickers: new Set<string>() })
  /**
   * 응답을 기다리는 해제(sending), 다시 조회를 기다리는 실패한 해제(failed),
   * 조회가 진행 중일 때 성공해 그 조회가 끝난 뒤 캐시에서 다시 빼야 하는 해제(confirmedDuringFetch)
   */
  let removals = newRemovals(auth.generation)

  function newRemovals(generation: number) {
    return {
      generation,
      sending: new Set<string>(),
      failed: new Set<string>(),
      confirmedDuringFetch: new Set<string>(),
    }
  }

  function removalsOf(generation: number) {
    if (removals.generation !== generation) removals = newRemovals(generation)
    return removals
  }

  /** 서버가 해제를 확인한 종목을 캐시에서 빼고 숨김을 푼다. 이후 조회에 다시 있으면(다른 곳에서 다시 찜) 보인다 */
  function confirmRemoved(generation: number, key: typeof queryKey.value, tickers: string[]) {
    // 상세 하트도 같은 목록을 보므로 캐시에서도 뺀다
    queryClient.setQueryData<InterestEtfList>(
      key,
      (old) => old && { ...old, items: old.items.filter((item) => !tickers.includes(item.ticker)) },
    )
    hide(generation, tickers, false)
  }

  /** 이 목록의 조회가 진행 중(연결을 기다리며 멈춘 때 포함)인지 */
  function isListFetching(key: typeof queryKey.value) {
    return (queryClient.getQueryState(key)?.fetchStatus ?? 'idle') !== 'idle'
  }

  /**
   * 진행 중이던 조회 응답은 그 사이 성공한 해제 전의 서버 상태일 수 있다. 조회가 끝나면 그 해제를 캐시에서 다시 뺀다.
   * 화면이 아니라 조회 캐시를 지켜보므로, 조회가 끝나기 전에 화면을 떠나도 상세 하트가 보는 캐시에 해제가 남는다
   */
  function confirmAfterFetch(generation: number, key: typeof queryKey.value) {
    const cache = queryClient.getQueryCache()
    const apply = () => {
      if (isListFetching(key)) return false
      unsubscribe()
      if (removals.generation !== generation || removals.confirmedDuringFetch.size === 0)
        return true
      const tickers = [...removals.confirmedDuringFetch]
      removals.confirmedDuringFetch.clear()
      confirmRemoved(generation, key, tickers)
      return true
    }
    const unsubscribe = cache.subscribe(() => void apply())
    apply()
  }

  function hiddenOf(generation: number) {
    return removed.value.generation === generation ? removed.value.tickers : new Set<string>()
  }

  function hide(generation: number, tickers: Iterable<string>, hidden: boolean) {
    const next = new Set(hiddenOf(generation))
    for (const ticker of tickers) {
      if (hidden) next.add(ticker)
      else next.delete(ticker)
    }
    removed.value = { generation, tickers: next }
  }

  async function remove(ticker: string) {
    const generation = auth.generation
    const key = queryKey.value
    // 응답을 기다리는 해제는 다시 조회한 목록에 있어도 숨긴 채 둔다(서버에 닿기 전에 읽은 목록일 수 있다)
    const { sending, failed, confirmedDuringFetch } = removalsOf(generation)
    hide(generation, [ticker], true)
    sending.add(ticker)
    let ok = true
    try {
      await deleteInterestEtf(ticker, { memberAuthGeneration: generation })
    } catch {
      ok = false
    }
    sending.delete(ticker)
    // 그사이 로그아웃·계정 전환이 있었으면 결과를 쓰지 않는다. 로그인이 지워져 보내지 못했거나(MemberAuthLostError)
    // 세대 변경으로 끊긴 요청도 여기서 멈추고, 화면은 로그인 안내로 바뀐다
    if (generation !== auth.generation || !auth.isLoggedIn) return
    if (ok && isListFetching(key)) {
      // 진행 중인 조회가 끝날 때까지 숨긴 채 두고, 끝나면 캐시에서 뺀다
      confirmedDuringFetch.add(ticker)
      confirmAfterFetch(generation, key)
    } else if (ok) {
      confirmRemoved(generation, key, [ticker])
    } else {
      failed.add(ticker)
    }
    if (sending.size > 0 || failed.size === 0) return

    const failedNow = [...failed]
    failed.clear()
    // 다시 조회를 시작할 때 끝나 있던 해제만 조회 결과로 맞춘다. 그 뒤에 누른 해제는 숨긴 채 둔다
    const settled = [...hiddenOf(generation)].filter(
      (t) => !sending.has(t) && !confirmedDuringFetch.has(t),
    )
    toast.show(DEFAULT_ERROR_MESSAGE)
    await query.refetch()
    if (generation !== auth.generation) return
    // 다시 조회가 실패하면 실패한 해제만 되살린다
    hide(generation, query.isError.value ? failedNow : settled, false)
  }

  return {
    items: computed(() =>
      (data.value?.items ?? []).filter((item) => !hiddenOf(auth.generation).has(item.ticker)),
    ),
    remove,
    baseDate: computed(() => data.value?.baseDate ?? null),
    /** 화면에 있는 동안 로그인이 지워졌다. 비회원은 들어올 때 라우터가 로그인 화면으로 보낸다 */
    needsLogin: computed(() => !auth.isLoggedIn),
    isPending: computed(() => auth.isLoggedIn && data.value === undefined && !isError.value),
    isError,
    retry: () => query.refetch(),
  }
}
