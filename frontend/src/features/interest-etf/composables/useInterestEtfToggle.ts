import { QueryClient, useQueryClient } from '@tanstack/vue-query'
import {
  computed,
  onScopeDispose,
  reactive,
  ref,
  type MaybeRefOrGetter,
  toRaw,
  toValue,
  watch,
} from 'vue'

import { useAuthStore } from '@/features/auth'
import { getErrorMessage, isRequestCanceled, MemberAuthLostError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { deleteInterestEtf, putInterestEtf } from '../api/interestEtfApi'
import { listFetchSeq, listResponseSeq } from '../api/listFetchSeq'
import { useInterestEtfs } from '../api/useInterestEtfs'

/** 한 종목의 관심 등록 상태. 같은 회원 안에서 다른 종목을 보고 오거나 화면을 다시 열어도 이어진다 */
type TickerState = {
  /** 아직 서버에 맞추지 못한 마지막 희망 상태. 기다리는 요청이 없으면 null이다 */
  desired: boolean | null
  /** 이 종목의 요청을 보내는 중인지. 한 종목의 요청은 한 번에 하나만 보낸다 */
  sending: boolean
  /** 보낸 요청이 성공해 서버가 확인해 준 상태와 그때의 조회 번호. 그 뒤에 시작한 조회로 목록을 받기 전까지 목록보다 앞선다 */
  sent: { value: boolean; seq: number } | null
}

/** 한 회원(인증 세대)의 종목별 상태 */
type MemberState = { generation: number; tickers: Map<string, TickerState> }

const IDLE: Readonly<TickerState> = Object.freeze({ desired: null, sending: false, sent: null })

/**
 * 앱(조회 캐시)마다 하나. 화면 인스턴스 밖에 두어, 요청 중에 다른 종목을 보고 오거나 화면을 떠났다 다시 열어도
 * 같은 종목의 진행 중 요청과 마지막 선택을 이어받는다 (MVP-W01·W02 공통: 같은 ETF의 요청은 순서대로)
 */
const registry = new WeakMap<QueryClient, MemberState>()

function memberState(queryClient: QueryClient, generation: number): MemberState {
  let state = registry.get(queryClient)
  // 로그인 상태가 바뀌면 이전 회원의 상태는 버린다. 나가 있던 요청은 세대를 보고 결과를 쓰지 않는다
  if (!state || state.generation !== generation) {
    state = reactive({ generation, tickers: new Map() }) as MemberState
    registry.set(queryClient, state)
  }
  return state
}

function ensureTickerState(member: MemberState, ticker: string): TickerState {
  if (!member.tickers.has(ticker)) {
    member.tickers.set(ticker, { desired: null, sending: false, sent: null })
  }
  return member.tickers.get(ticker)!
}

/**
 * 상세 화면 하트로 관심 등록·해제 (MVP-W01·W02, 공통 동시성 처리). 화면은 이 합성 함수만 쓴다.
 * 등록·해제는 원하는 최종 상태를 보내는 멱등 요청이고, 같은 회원·같은 종목의 요청은 화면을 옮겨도 순서대로 보낸다.
 * <ul>
 *   <li>처음 상태는 내 관심 ETF 목록에 종목이 있는지로 정한다. 비회원은 빈 하트다.</li>
 *   <li>누르면 하트를 바로 바꾼다. 요청 중에 누르면 마지막 희망 상태만 기억하고, 앞 요청이 끝난 뒤 그것과 다르면 한 번 더 보낸다.</li>
 *   <li>거절·시간 초과·끊김·취소면 관심 목록을 다시 읽어 서버 상태로 그린다. 기다리던 희망 상태는 보내지 않는다.</li>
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

  const member = computed(() => memberState(queryClient, auth.generation))
  const current = computed<Readonly<TickerState>>(
    () => member.value.tickers.get(toValue(ticker)) ?? IDLE,
  )
  /** 화면이 로그인 안내를 띄워야 하는지 */
  const needsLogin = ref(false)

  // 요청 성공 뒤에 시작한 조회의 목록을 받으면 그것이 서버 상태다. 요청 전·중에 시작한 조회의 늦은 응답은 하트를 덮지 않는다.
  // 받은 시각은 앞 응답과 같은 밀리초일 수 있어, 새 목록 객체가 들어온 것과 그 응답의 시작 번호로 판단한다
  watch(
    () => query.data.value,
    (data) => {
      // 화면에 오는 목록은 반응형 감싸기라 원래 객체로 찾는다
      const seq = data ? listResponseSeq(toRaw(data)) : undefined
      if (seq === undefined) return
      for (const state of member.value.tickers.values()) {
        if (state.sent && seq > state.sent.seq) state.sent = null
      }
    },
  )

  const inList = computed(
    () => query.data.value?.items.some((item) => item.ticker === toValue(ticker)) ?? false,
  )
  const confirmedOf = (state: Readonly<TickerState>) => state.sent?.value ?? inList.value
  /** 하트에 보이는 상태. 요청 중에는 마지막 희망 상태, 아니면 서버 상태다 */
  const isInterested = computed(
    () => auth.isLoggedIn && (current.value.desired ?? confirmedOf(current.value)),
  )
  /**
   * 하트를 누를 수 있는지. 회원은 관심 목록을 받아 서버 상태를 알 때만 누른다(모르는 채 빈 하트로 덮지 않게).
   * 목록을 다시 읽는 동안(연결을 기다리며 멈춘 때 포함)에도 막아, 읽기가 끝나기 전 옛 상태를 보고 누르지 않게 한다.
   * 다시 읽기가 실패하면 마지막으로 받은 목록으로 다시 누를 수 있다
   */
  const canToggle = computed(
    () =>
      !auth.isLoggedIn || (query.data.value !== undefined && query.fetchStatus.value === 'idle'),
  )

  // 종목이나 로그인 상태가 바뀌면 앞 화면의 로그인 안내 요청은 버린다
  watch([() => toValue(ticker), () => auth.generation], () => {
    needsLogin.value = false
  })
  let disposed = false
  onScopeDispose(() => {
    disposed = true
  })

  function toggle() {
    if (!auth.isLoggedIn) {
      void promptLoginIfGuest()
      return
    }
    if (!canToggle.value) return
    const symbol = toValue(ticker)
    const state = ensureTickerState(member.value, symbol)
    state.desired = !(state.desired ?? confirmedOf(state))
    // 앞 요청이 아직 나가 있으면(다른 종목을 보고 왔거나 화면을 다시 열었어도) 그 요청이 끝난 뒤 이어서 보낸다
    if (!state.sending) void flush(symbol, state)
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

  /** 이 종목의 마지막 희망 상태가 서버 상태와 같아질 때까지 한 번에 하나씩 보낸다. 화면을 옮기거나 떠나도 끝까지 보낸다 */
  async function flush(symbol: string, state: TickerState) {
    state.sending = true
    const memberAuthGeneration = auth.generation
    const key = queryKey.value
    // 같은 회원인 동안만 결과를 쓴다. 로그인 상태가 바뀌면 이 상태는 버려진 회원의 것이다
    const isSameMember = () => auth.generation === memberAuthGeneration
    const isShowing = () => !disposed && toValue(ticker) === symbol
    let known = confirmedOf(state)
    let changed = false
    try {
      while (isSameMember() && state.desired !== null && state.desired !== known) {
        const target = state.desired
        try {
          if (target) await putInterestEtf(symbol, { memberAuthGeneration })
          else await deleteInterestEtf(symbol, { memberAuthGeneration })
        } catch (error) {
          if (!isSameMember()) {
            // 이 요청이 로그인을 지웠다면, 이 종목을 비회원으로 보고 있는 한 로그인 안내를 띄운다. 다시 보내지는 않는다
            if (error instanceof MemberAuthLostError && isShowing() && !auth.isLoggedIn) {
              needsLogin.value = true
            }
            // 서버에 반영됐을 수 있으니 이 회원의 목록을 다음에 열 때 다시 읽게 한다
            return markListStale()
          }
          await handleFailure(error)
          return
        }
        changed = true
        if (!isSameMember()) return
        known = target
        state.sent = { value: target, seq: listFetchSeq(queryClient) }
      }
    } finally {
      state.sending = false
      // 서버에 맞췄으면 희망 상태를 비운다. 실패 정리 중 다시 누른 상태는 남겨 화면이 마지막 선택을 보이게 한다
      if (state.desired === known) state.desired = null
      // 관심 목록이 바뀌었으니 다음에 열 때 다시 읽는다. 지금 다시 읽지는 않는다(하트는 응답으로 이미 안다)
      if (changed) markListStale()
    }

    function markListStale() {
      void queryClient.invalidateQueries({ queryKey: key, exact: true, refetchType: 'none' })
    }

    /** 확정 못 한 요청의 실패를 정리한다. 기다리던 희망 상태는 버리고 화면은 서버 상태를 따른다 */
    async function handleFailure(error: unknown) {
      state.desired = null
      // 앞서 성공한 요청의 결과(sent)는 남긴다. 다시 읽은 목록이 오면 그것으로 바뀌고,
      // 다시 읽기도 실패하면 해제·등록 전 캐시보다 마지막으로 서버가 확인해 준 상태가 맞다
      if (error instanceof MemberAuthLostError) {
        if (isShowing()) needsLogin.value = true
        return
      }
      // 취소는 알리지 않는다. 떠난 화면의 실패도 알리지 않지만 목록은 다시 읽는다
      if (!isRequestCanceled(error) && !disposed) toast.show(getErrorMessage(error))
      // 거절이든 불확실(시간 초과·끊김·취소)이든 서버 상태를 다시 읽어 맞춘다 (MVP-W01).
      // 목록을 보고 있는 화면이 있으면 바로, 없으면 다음에 열 때 읽는다
      await queryClient.invalidateQueries({ queryKey: key, exact: true })
      known = confirmedOf(state)
    }
  }

  return {
    isInterested,
    canToggle,
    isSending: computed(() => current.value.sending),
    toggle,
    needsLogin,
    clearNeedsLogin,
  }
}
