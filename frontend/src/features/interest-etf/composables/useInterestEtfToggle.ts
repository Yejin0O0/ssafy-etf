import { useQueryClient } from '@tanstack/vue-query'
import { computed, onScopeDispose, ref, type MaybeRefOrGetter, toValue, watch } from 'vue'

import { useAuthStore } from '@/features/auth'
import { getErrorMessage, isRequestCanceled, MemberAuthLostError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { deleteInterestEtf, putInterestEtf } from '../api/interestEtfApi'
import { useInterestEtfs } from '../api/useInterestEtfs'

/**
 * 상세 화면 하트로 관심 등록·해제 (MVP-W01·W02, 공통 동시성 처리). 화면은 이 합성 함수만 쓴다.
 * 등록·해제는 원하는 최종 상태를 보내는 멱등 요청이고, 같은 화면의 요청은 순서대로 보낸다.
 * <ul>
 *   <li>처음 상태는 내 관심 ETF 목록에 종목이 있는지로 정한다. 비회원은 빈 하트다.</li>
 *   <li>누르면 하트를 바로 바꾼다. 요청 중에 누르면 마지막 희망 상태만 기억하고, 앞 요청이 끝난 뒤 그것과 다르면 한 번 더 보낸다.</li>
 *   <li>거절·시간 초과·끊김이면 알리고 관심 목록을 다시 읽어 서버 상태로 그린다. 기다리던 희망 상태는 보내지 않는다.</li>
 *   <li>보낼 때 로그인이 지워졌으면(MemberAuthLostError) 다시 보내지 않고 로그인 안내를 요청한다.</li>
 *   <li>비회원은 요청 없이 로그인 안내를 요청한다. 로그인 뒤 자동으로 관심 등록하지 않는다 (MVP-A03).</li>
 * </ul>
 * 관심 등록·해제해도 ETF 목록과 AI 추천 카드는 다시 읽게 하지 않는다. 추천에는 다음 추천 갱신 때 반영된다 (MVP-W01).
 */
export function useInterestEtfToggle(ticker: MaybeRefOrGetter<string>) {
  const auth = useAuthStore()
  const queryClient = useQueryClient()
  const toast = useToast()
  const { query, queryKey } = useInterestEtfs()

  /** 요청이 끝나기 전의 마지막 희망 상태. 기다리는 요청이 없으면 null이다 */
  const desired = ref<boolean | null>(null)
  const isSending = ref(false)
  /** 화면이 로그인 안내를 띄워야 하는지 */
  const needsLogin = ref(false)

  /** 관심 목록 조회가 시작될 때마다 올라가는 번호. 어느 조회가 요청 성공 뒤에 시작됐는지 가른다 */
  let fetchSeq = 0
  watch(
    () => query.fetchStatus.value,
    (status) => {
      if (status === 'fetching') fetchSeq += 1
    },
    { flush: 'sync' },
  )
  /**
   * 이 화면에서 보낸 요청이 성공해 서버가 확인해 준 종목별 상태와, 그때의 조회 번호.
   * 그 뒤에 시작한 조회로 목록을 새로 받기 전까지 목록보다 앞선다. 같은 화면에서 다른 종목을 보고 돌아와도 남는다
   */
  const sent = ref(new Map<string, { value: boolean; seq: number }>())
  // 요청 성공 뒤에 시작한 조회의 목록을 받으면 그것이 서버 상태다. 요청 전에 시작한 조회의 늦은 응답은 하트를 덮지 않는다
  watch(
    () => query.dataUpdatedAt.value,
    () => {
      for (const [symbol, entry] of sent.value) {
        if (fetchSeq > entry.seq) sent.value.delete(symbol)
      }
    },
  )

  const inList = computed(
    () => query.data.value?.items.some((item) => item.ticker === toValue(ticker)) ?? false,
  )
  const confirmed = computed(() => sent.value.get(toValue(ticker))?.value ?? inList.value)
  /** 하트에 보이는 상태. 요청 중에는 마지막 희망 상태, 아니면 서버 상태다 */
  const isInterested = computed(() => auth.isLoggedIn && (desired.value ?? confirmed.value))
  /**
   * 하트를 누를 수 있는지. 회원은 관심 목록을 받아 서버 상태를 알 때만 누른다(모르는 채 빈 하트로 덮지 않게).
   * 목록을 다시 읽는 동안에도 막아, 읽기가 끝나기 전 옛 상태를 보고 누르지 않게 한다.
   * 다시 읽기가 실패하면 마지막으로 받은 목록으로 다시 누를 수 있다
   */
  const canToggle = computed(
    () => !auth.isLoggedIn || (query.data.value !== undefined && !query.isFetching.value),
  )

  /** 보내는 일(flush)이 속한 문맥(로그인 상태·종목)의 번호. 바뀌면 이전 문맥의 요청은 결과를 화면에 쓰지 않는다 */
  let contextId = 0
  function startNewContext() {
    contextId += 1
    desired.value = null
    isSending.value = false
    needsLogin.value = false
  }
  watch(() => toValue(ticker), startNewContext, { flush: 'sync' })
  // 로그인 상태가 바뀌면 이전 회원이 보낸 결과도 버린다
  watch(
    () => auth.generation,
    () => {
      startNewContext()
      sent.value.clear()
    },
    { flush: 'sync' },
  )
  let disposed = false
  onScopeDispose(() => {
    disposed = true
    startNewContext()
  })

  function toggle() {
    if (!auth.isLoggedIn) {
      void promptLoginIfGuest()
      return
    }
    if (!canToggle.value) return
    desired.value = !(desired.value ?? confirmed.value)
    if (!isSending.value) void flush()
  }

  /**
   * 새로 연 화면은 로그인 복원이 끝나기 전까지 비회원처럼 보인다. 복원을 기다린 뒤에도 비회원일 때만 로그인 안내를 띄운다.
   * 다른 탭의 로그인을 따라가는 중이거나 그사이 로그인 상태가 바뀌었으면 띄우지 않는다
   */
  async function promptLoginIfGuest() {
    const generation = auth.generation
    await auth.whenRestored()
    if (disposed || auth.isLoggedIn || auth.isFollowingSession) return
    if (auth.generation !== generation) return
    needsLogin.value = true
  }

  function clearNeedsLogin() {
    needsLogin.value = false
  }

  /** 마지막 희망 상태가 서버 상태와 같아질 때까지 한 번에 하나씩 보낸다 */
  async function flush() {
    isSending.value = true
    const myContext = contextId
    const memberAuthGeneration = auth.generation
    const key = queryKey.value
    const symbol = toValue(ticker)
    const isCurrent = () => contextId === myContext
    let known = confirmed.value
    let changed = false
    try {
      while (isCurrent() && desired.value !== null && desired.value !== known) {
        const target = desired.value
        try {
          if (target) await putInterestEtf(symbol, { memberAuthGeneration })
          else await deleteInterestEtf(symbol, { memberAuthGeneration })
        } catch (error) {
          if (!isCurrent()) {
            // 이 요청이 로그인을 지웠다면, 같은 화면에 비회원으로 남아 있는 한 로그인 안내를 띄운다. 다시 보내지는 않는다
            if (
              error instanceof MemberAuthLostError &&
              !disposed &&
              !auth.isLoggedIn &&
              toValue(ticker) === symbol
            ) {
              needsLogin.value = true
            }
            // 서버에 반영됐을 수 있다. 같은 회원의 목록을 지금 보고 있으면 바로, 아니면 다음에 열 때 다시 읽는다
            void queryClient.invalidateQueries({ queryKey: key, exact: true })
            return
          }
          await handleFailure(error)
          return
        }
        changed = true
        // 문맥이 바뀌어도 같은 회원이면 이 종목의 확인된 상태로 남긴다(다른 종목을 보고 돌아와도 맞게)
        if (auth.generation === memberAuthGeneration) {
          sent.value.set(symbol, { value: target, seq: fetchSeq })
        }
        if (!isCurrent()) return
        known = target
      }
    } finally {
      if (isCurrent()) {
        desired.value = null
        isSending.value = false
      }
      // 관심 목록이 바뀌었으니 다음에 열 때 다시 읽는다. 지금 다시 읽지는 않는다(이 화면은 응답으로 이미 안다)
      if (changed) markListStale()
    }

    function markListStale() {
      void queryClient.invalidateQueries({ queryKey: key, exact: true, refetchType: 'none' })
    }

    /** 확정 못 한 요청의 실패를 정리한다. 기다리던 희망 상태는 버리고 화면은 서버 상태를 따른다 */
    async function handleFailure(error: unknown) {
      desired.value = null
      sent.value.delete(symbol)
      if (error instanceof MemberAuthLostError) {
        needsLogin.value = true
        return
      }
      // 취소는 사용자에게 알리지 않지만, 서버에 반영됐을 수 있어 다시 읽는다
      if (!isRequestCanceled(error)) toast.show(getErrorMessage(error))
      // 거절이든 불확실(시간 초과·끊김·취소)이든 서버 상태를 다시 읽어 맞춘다 (MVP-W01)
      await query.refetch()
    }
  }

  return {
    isInterested,
    canToggle,
    isSending,
    toggle,
    needsLogin,
    clearNeedsLogin,
  }
}
