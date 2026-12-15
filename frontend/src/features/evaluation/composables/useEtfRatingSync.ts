import { useQueryClient } from '@tanstack/vue-query'
import { computed, onScopeDispose, ref, type MaybeRefOrGetter, toValue, watch } from 'vue'

import { useAuthStore } from '@/features/auth'
import { getErrorMessage, isRequestCanceled, MemberAuthLostError, NetworkError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { putEtfRating } from '../api/evaluationApi'
import { useEtfRating } from '../api/useEtfRating'
import type { EtfRatingChoice, EtfRatingResult, EtfRatingValue } from '../types'

/**
 * 조회 키마다, 화면을 떠난 요청이 끝난 횟수. 요청을 보내는 동안 이 값이 바뀌었으면 떠난 요청이 그 뒤에 반영됐을 수 있어
 * 자기 응답을 서버 상태로 믿지 않는다.
 */
const leftCompletions = new Map<string, number>()
const leftCount = (key: readonly unknown[]) => leftCompletions.get(JSON.stringify(key)) ?? 0

/**
 * 평가 조회와 남기기 (MVP-D08·D09, MVP-D08 보충 평가 동시성 처리). 화면은 이 합성 함수만 쓴다.
 * 평가 요청은 원하는 최종 상태(LIKE·DISLIKE·NONE)를 보내는 멱등 요청이고, 같은 화면의 요청은 순서대로 보낸다.
 * <ul>
 *   <li>같은 버튼을 다시 누르면 NONE, 반대 버튼을 누르면 그 상태가 희망 상태가 된다. 요청 중에 누르면 마지막 희망 상태만 기억하고,
 *       앞 요청이 끝난 뒤 서버 상태와 다르면 한 번 더 보낸다. 끝나면 화면은 서버 응답이다.</li>
 *   <li>4xx·5xx 응답이면 알리고 GET으로 서버 상태에 다시 맞춘다. 기다리던 희망 상태는 보내지 않는다.</li>
 *   <li>시간 초과·끊김(NetworkError)은 서버가 받았는지 모른다. GET으로 읽지 않고 그때의 최종 희망 상태로 같은 PUT을 한 번만
 *       다시 보내 그 응답을 쓴다. 또 불확실하면 안내하고 마지막으로 확인한 서버 상태로 둔다. 시간 초과된 PUT이 서버에 늦게
 *       반영돼 뒤에 보낸 다른 상태를 덮는 경우는 보장하지 않는다(서버는 요청 순서를 검사하지 않는다).</li>
 *   <li>로그인 뒤 이어서 반영(apply)은 재클릭 취소 없이 누른 버튼의 상태를 그 희망 상태로 두고 같은 경로로 보낸다.</li>
 *   <li>보낼 때 로그인이 지워졌으면(MemberAuthLostError) 다시 보내지 않고 로그인 안내를 요청한다.</li>
 * </ul>
 * 조회 결과는 로그인 상태(인증 세대·로그인 여부)별로 따로 두어, 로그아웃·계정 전환 뒤 이전 회원의 '내 평가'가 남지 않는다.
 */
export function useEtfRatingSync(
  ticker: MaybeRefOrGetter<string>,
  options: { enabled?: MaybeRefOrGetter<boolean> } = {},
) {
  const auth = useAuthStore()
  const queryClient = useQueryClient()
  const toast = useToast()
  const { query, queryKey } = useEtfRating(ticker, options.enabled)

  /** 요청이 끝나기 전의 마지막 희망 상태. 기다리는 요청이 없으면 null이다 */
  const desired = ref<EtfRatingChoice | null>(null)
  const isSending = ref(false)
  /** 화면이 로그인 안내를 띄워야 하는지 */
  const needsLogin = ref(false)

  const result = computed<EtfRatingResult | undefined>(() => query.data.value)
  /** 서버가 마지막으로 확인해 준 내 평가 */
  const confirmed = computed<EtfRatingChoice>(() => query.data.value?.myRating ?? 'NONE')
  /** 버튼에 보이는 내 평가. 요청 중에는 마지막 희망 상태, 아니면 서버 상태다 */
  const myRating = computed<EtfRatingValue | null>(() => {
    const shown = desired.value ?? confirmed.value
    return shown === 'NONE' ? null : shown
  })

  /**
   * 보내는 일(flush)이 속한 문맥(로그인 상태·종목)의 번호. 문맥이 바뀌면 올라가서, 이전 문맥에서 나가 있던 요청은
   * 결과를 화면에 쓰지도, 새 문맥의 상태(desired·isSending)를 건드리지도 못한다.
   */
  let contextId = 0
  // 로그인 상태나 종목이 바뀌면 이전 문맥의 희망 상태와 보내는 중 표시를 버려, 새 문맥에서 누른 평가가 바로 나가게 한다.
  // 같은 컴포넌트를 재사용하는 라우트(/etf/:ticker)에서 종목만 바뀌는 경우도 같다
  function startNewContext() {
    contextId += 1
    desired.value = null
    isSending.value = false
    needsLogin.value = false
  }
  watch([() => auth.generation, () => toValue(ticker)], startNewContext, { flush: 'sync' })
  // 평가 영역이 사라지면(다른 화면으로 떠남) 나가 있던 요청도 이전 문맥이 되어, 실패해도 다시 보내지 않는다
  let disposed = false
  onScopeDispose(() => {
    disposed = true
    startNewContext()
  })

  /** 좋아요·별로예요 버튼을 눌렀다. 같은 버튼을 다시 누르면 평가를 지운다 */
  function select(choice: EtfRatingValue) {
    if (!auth.isLoggedIn) {
      needsLogin.value = true
      return
    }
    if (query.data.value === undefined) return
    const current = desired.value ?? confirmed.value
    desired.value = current === choice ? 'NONE' : choice
    if (!isSending.value) void flush()
  }

  /**
   * 로그인 뒤 비회원이 고른 평가를 이어서 반영한다 (#239). 재클릭 취소 규칙 없이 그 버튼 그대로의 최종 상태를 보낸다.
   * 비회원이거나 평가 조회 전이면 보내지 않는다
   */
  function apply(choice: EtfRatingValue) {
    if (!auth.isLoggedIn || query.data.value === undefined) return
    desired.value = choice
    if (!isSending.value) void flush()
  }

  function clearNeedsLogin() {
    needsLogin.value = false
  }

  /** 마지막 희망 상태가 서버 상태와 같아질 때까지 한 번에 하나씩 보낸다 */
  async function flush() {
    isSending.value = true
    // 보낸 시점의 문맥과 조회 키. 그사이 로그인 상태나 종목이 바뀌면 이 요청의 결과는 화면에 쓰지 않는다
    const myContext = contextId
    const startedGeneration = auth.generation
    const key = queryKey.value
    const symbol = toValue(ticker)
    const isCurrent = () => contextId === myContext
    // 서버 상태로 확인한 평가. 확인하지 못했으면 undefined라, 남은 희망 상태를 그대로 보낸다(최종 상태 요청이라 다시 보내도 결과가 같다)
    let known: EtfRatingChoice | undefined = confirmed.value
    try {
      while (isCurrent() && desired.value !== null && desired.value !== known) {
        let response: EtfRatingResult
        const leftBefore = leftCount(key)
        try {
          response = await sendWithRetry(symbol, startedGeneration, desired, isCurrent)
        } catch (error) {
          if (!isCurrent()) {
            // 이 요청이 로그인 만료로 실패하며 로그인 상태를 지웠다면, 같은 화면에 남아 있는 한 첫 클릭에 로그인 안내를 띄운다.
            // 다른 종목으로 옮겼거나 화면을 떠났으면 안내하지 않는다. 어느 쪽이든 다시 보내지는 않는다
            if (error instanceof MemberAuthLostError && !disposed && toValue(ticker) === symbol) {
              needsLogin.value = true
            }
            return refreshLeftQuery()
          }
          const refreshed = await handleFailure(error)
          // 실패를 정리하는 동안 누른 평가가 남아 있으면 이어서 보낸다. 서버 상태를 다시 읽었으면 그것과 비교하고,
          // 읽지 못했으면 이전 조회 결과를 확인된 값으로 보지 않는다
          known = refreshed ? confirmed.value : undefined
          continue
        }
        if (!isCurrent()) return refreshLeftQuery()
        if (leftCount(key) !== leftBefore) {
          // 그사이 떠난 화면의 요청이 끝나 이 응답보다 나중에 반영됐을 수 있어 이 응답을 서버 상태로 믿지 않는다.
          // 마지막 선택을 최종 상태로 한 번 더 보내 서버를 그 선택에 맞춘다(조회 결과에 기대지 않아 조회가 실패해도 선택을 잃지 않는다)
          known = undefined
          continue
        }
        // 요청 중에 시작된 재조회가 변경 전 상태로 늦게 도착해 이 응답을 덮지 않게 한다
        await queryClient.cancelQueries({ queryKey: key, exact: true })
        queryClient.setQueryData(key, response)
        known = response.myRating ?? 'NONE'
      }
    } finally {
      // 이전 문맥의 요청은 새 문맥의 상태를 건드리지 않는다. 보낼 것이 없거나 실패했으면 화면은 서버 상태(조회 결과)를 따른다
      if (isCurrent()) {
        desired.value = null
        isSending.value = false
      }
    }

    /**
     * 문맥을 떠난 요청이 끝났다. 결과를 쓰지는 않지만 서버 상태가 바뀌었을 수 있으므로, 그 회원·종목의 조회를 다시 읽게 한다.
     * 같은 종목으로 돌아온 화면은 다시 읽은 서버 상태를 보고, 화면이 없으면 다음에 열 때 읽는다.
     * 응답을 그대로 쓰지 않는 것은 돌아온 화면에서 그사이 보낸 더 새로운 평가를 덮지 않기 위해서다.
     */
    function refreshLeftQuery() {
      leftCompletions.set(JSON.stringify(key), leftCount(key) + 1)
      void queryClient.invalidateQueries({ queryKey: key, exact: true })
    }

    /**
     * 확정 못 한 요청의 실패를 정리한다. 화면은 서버 상태로 돌아가므로 기다리던 희망 상태는 버린다.
     * 다시 읽는 동안 새로 누른 평가는 버리지 않고 호출한 쪽이 이어서 보낸다.
     *
     * @returns 서버 상태를 다시 읽어 확인했으면 true
     */
    async function handleFailure(error: unknown): Promise<boolean> {
      desired.value = null
      if (error instanceof MemberAuthLostError) {
        needsLogin.value = true
        return false
      }
      if (isRequestCanceled(error)) return false
      toast.show(getErrorMessage(error))
      // 다시 보내고도 확인하지 못했다(NetworkError)면 읽지 않고 마지막으로 확인한 서버 상태로 둔다
      if (error instanceof NetworkError) return false
      // 거절당했으니 서버 상태를 다시 읽어 맞춘다. 이 읽기도 실패하면 조회는 이전 결과를 지우지 않은 채 오류 상태가 되어,
      // 버튼은 마지막으로 확인한 서버 상태로 남고 평가 영역은 오류와 '다시 시도'를 보여준다(화면이 서버와 어긋난 채 남지 않는다)
      const refetched = await query.refetch()
      return !refetched.isError
    }
  }

  return {
    /** 평가 결과. 아직 받지 못했으면 undefined */
    result,
    myRating,
    isPending: computed(() => query.isPending.value && query.fetchStatus.value !== 'idle'),
    isError: computed(() => query.isError.value),
    isSending,
    refetch: () => query.refetch(),
    select,
    apply,
    needsLogin,
    clearNeedsLogin,
  }
}

/**
 * 첫 시도가 시간 초과·끊김이면 서버가 받았는지 모르므로, 그때의 최종 희망 상태로 같은 PUT을 한 번만 다시 보낸다.
 * 희망 상태는 멱등이라 앞 요청이 반영됐어도 결과가 같다.
 * 그사이 종목이나 로그인 상태가 바뀌었으면 지금의 희망 상태는 다른 종목·회원의 것이므로 다시 보내지 않고 끝낸다.
 */
async function sendWithRetry(
  ticker: string,
  memberAuthGeneration: number,
  desired: { value: EtfRatingChoice | null },
  isCurrent: () => boolean,
): Promise<EtfRatingResult> {
  const first = desired.value ?? 'NONE'
  try {
    return await putEtfRating(ticker, first, { memberAuthGeneration })
  } catch (error) {
    if (!(error instanceof NetworkError) || !isCurrent()) throw error
    return await putEtfRating(ticker, desired.value ?? first, { memberAuthGeneration })
  }
}
