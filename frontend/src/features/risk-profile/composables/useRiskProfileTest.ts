import { computed, onScopeDispose, ref, watch } from 'vue'
import { useAuthStore } from '@/features/auth'
import {
  ApiError,
  getErrorMessage,
  isRequestCanceled,
  MemberAuthLostError,
  NetworkError,
} from '@/shared/api'
import { recordRiskProfileEvent } from '../api/riskProfileEvents'
import { useRiskProfileQuestions } from '../api/useRiskProfileQuestions'
import { useSubmitRiskProfileResult } from '../api/useSubmitRiskProfileResult'
import { saveGuestResult } from '../guestResultStorage'
import type { PausedAttempt } from '../pausedAttemptStorage'
import { buildSubmitRequest, HOME_ENTRY, type SubmitEntry } from '../submitRequest'
import type { GuestRiskProfileResult, RiskProfileResult } from '../types'

export type TestStep =
  'start' | 'loading' | 'resumeLoadFailed' | 'question' | 'submitting' | 'submitFailed'

/** resend: 같은 본문으로 다시 보낼 수 있다. restart: 처음부터 새 시도로 해야 한다 */
export type SubmitFailure = { action: 'resend' | 'restart'; message: string }

const RESEND_MESSAGE = '결과를 받지 못했어요. 답은 그대로 두었으니 다시 보내 주세요.'
const RESTART_MESSAGE = '이 테스트는 이어갈 수 없어요. 처음부터 다시 해 주세요'
const RESTART_CODES = new Set([
  'RISK_PROFILE_QUESTION_VERSION_CHANGED',
  'RISK_PROFILE_ATTEMPT_CONFLICT',
  'RISK_PROFILE_ATTEMPT_EXPIRED',
])

// 결과를 못 받았으면 같은 시도로 다시 보낸다. 서버가 이미 채점했으면 첫 결과가 돌아온다.
// 응답 없음(네트워크·시간 초과·5xx)과 로그인 상태가 바뀐 경우(401, 인증 전환으로 취소)가 여기다.
// 그 밖의 거절은 이 시도로 더 할 수 없다 (MVP-T04 보충)
function toSubmitFailure(error: unknown): SubmitFailure {
  if (
    error instanceof NetworkError ||
    isRequestCanceled(error) ||
    (error instanceof ApiError && (error.status >= 500 || error.status === 401))
  ) {
    return { action: 'resend', message: RESEND_MESSAGE }
  }
  if (error instanceof ApiError && RESTART_CODES.has(error.code)) {
    return { action: 'restart', message: getErrorMessage(error) }
  }
  // 예상하지 못한 오류는 개발자가 볼 수 있게 남긴다
  console.error(error)
  return { action: 'restart', message: RESTART_MESSAGE }
}

// 탭 저장소에 남기지 못해도(막힘·가득 참) 결과 화면으로 간다. 결과 화면은 새로고침 전까지 방금 결과를 읽는다
function keepGuestResult(result: GuestRiskProfileResult) {
  try {
    saveGuestResult(result)
  } catch (error) {
    console.error(error)
  }
}

/**
 * 투자 스타일 테스트 한 시도의 흐름 (MVP-T01~T04). 화면을 떠나면 상태를 버린다(이어하기 없음).
 * 예외로 로그인하러 떠난 시도는 pause로 꺼내 두었다가 resume으로 이어간다 (#190).
 * readEntry는 [시작하기]를 누를 때 이 시도의 진입 경로를 읽는다. 없으면 홈에서 온 시작이다
 */
export function useRiskProfileTest(readEntry?: () => SubmitEntry) {
  const attemptId = ref<string | null>(null)
  let entry: SubmitEntry | undefined
  // 이 시도의 저장 범위. [비회원으로 계속]으로 시작했으면 도중에 로그인돼도 비회원으로 저장한다 (#153)
  let asGuest = false
  const questions = useRiskProfileQuestions(attemptId)

  const items = computed(() => questions.data.value?.items ?? [])
  const index = ref(0)
  const current = computed(() => items.value[index.value])
  const isLast = computed(() => items.value.length > 0 && index.value === items.value.length - 1)
  // 문항 ID → 고른 선택지 ID. [이전]으로 돌아가 바꾸면 덮어쓴다 (MVP-T03)
  const answers = ref<Record<string, string>>({})
  const isComplete = computed(
    () => items.value.length > 0 && items.value.every((q) => answers.value[q.questionId]),
  )

  const submission = useSubmitRiskProfileResult()
  const auth = useAuthStore()

  // 화면을 떠나면 시도를 버린다. 그 뒤에 온 응답은 탭 상태에 반영하지 않는다
  let disposed = false
  onScopeDispose(() => (disposed = true))

  const submitFailure = ref<SubmitFailure | null>(null)

  // 문항이 하나도 없으면 조회 실패와 같이 시작 화면에 안내한다
  const isLoadFailed = computed(
    () =>
      questions.isError.value || (questions.data.value !== undefined && items.value.length === 0),
  )
  // 결과를 기다리는 동안 두 번 보내지 않는다. isPending은 다음 틱에 바뀌어 바로 막지 못한다
  const isSending = ref(false)

  const resumedVersion = ref<number | null>(null)

  const step = computed<TestStep>(() => {
    if (isSending.value || submission.isPending.value) return 'submitting'
    if (submitFailure.value) return 'submitFailed'
    if (attemptId.value === null) return 'start'
    if (resumedVersion.value !== null && isLoadFailed.value) {
      return questions.isFetching.value ? 'loading' : 'resumeLoadFailed'
    }
    if (isLoadFailed.value) return 'start'
    if (!questions.data.value) return 'loading'
    return 'question'
  })
  const startError = computed(() =>
    isLoadFailed.value ? '문항을 불러오지 못했어요. 잠시 후 다시 시작해 주세요.' : '',
  )

  // [시작하기]를 누를 때마다 새 시도다 (MVP-T04 보충). 시작 기록은 기다리지 않는다 (MVP-T11)
  // options.asGuest: 사용자가 비회원 저장을 고른 시도다. 첫 제출과 다시 보내기 모두 비회원으로 보낸다
  function start(options: { asGuest?: boolean } = {}) {
    const id = crypto.randomUUID()
    attemptId.value = id
    asGuest = options.asGuest ?? false
    resumedVersion.value = null
    entry = readEntry?.()
    index.value = 0
    answers.value = {}
    submitFailure.value = null
    const { entryPath, channel } = entry ?? HOME_ENTRY
    void recordRiskProfileEvent({
      eventType: 'test_start',
      attemptId: id,
      entryPath,
      ...(channel ? { channel } : {}),
    })
  }

  // 이어가는 시도의 문항 버전. 다시 받은 문항의 버전이 다르면 남긴 답이 맞지 않으니 버린다
  watch(
    () => questions.data.value,
    (list) => {
      if (!list?.items.length || resumedVersion.value === null) return
      const sameVersion = list.questionVersion === resumedVersion.value
      resumedVersion.value = null
      if (!sameVersion) restart()
      else index.value = Math.min(index.value, Math.max(list.items.length - 1, 0))
    },
  )

  /**
   * 로그인하러 떠날 때 남길 이 시도 (#190). 문항을 받기 전이면 없다.
   * 비회원을 고른 시도는 로그인 상태를 따르지 않으므로 남기지 않는다
   */
  function pause(): PausedAttempt | null {
    const list = questions.data.value
    if (!attemptId.value || !list || asGuest) return null
    return {
      attemptId: attemptId.value,
      questionVersion: list.questionVersion,
      answers: { ...answers.value },
      index: index.value,
      entry: entry ?? HOME_ENTRY,
    }
  }

  /** 남겨 둔 시도를 같은 시도 ID로 이어간다. 새 시도가 아니라 시작을 다시 남기지 않는다 (#190, MVP-T11) */
  function resume(paused: PausedAttempt) {
    attemptId.value = paused.attemptId
    asGuest = false
    entry = paused.entry
    index.value = paused.index
    answers.value = { ...paused.answers }
    submitFailure.value = null
    resumedVersion.value = paused.questionVersion
  }

  // [다시 하기]: 이 시도를 버리고 시작 화면으로 간다
  function restart() {
    attemptId.value = null
    submitFailure.value = null
  }

  // 답을 고르면 다음 문항으로 간다. 마지막 문항은 [결과 보기]로 제출한다
  function choose(optionId: string) {
    const question = current.value
    if (!question) return
    answers.value = { ...answers.value, [question.questionId]: optionId }
    if (!isLast.value) index.value += 1
  }

  function back() {
    if (index.value > 0) index.value -= 1
  }

  /**
   * 11문항을 모두 답했을 때만 보낸다. 비회원 결과는 resultId와 함께 탭에 둔다 (ADR 0018).
   * 회원 결과(resultId 없음)는 계정에 저장되므로 탭에 넣지 않고, 결과 페이지로 메모리에만 넘긴다.
   * options.memberAuthGeneration: 화면이 회원으로 확인한 인증 세대. 보낼 때 로그인이 지워졌거나 세대가 바뀌었으면
   * 보내지 않고 MemberAuthLostError를 던진다. 화면이 다시 확인한다 (#194)
   */
  async function submit(
    options: { asGuest?: boolean; memberAuthGeneration?: number } = {},
  ): Promise<RiskProfileResult | null> {
    const list = questions.data.value
    if (isSending.value || !attemptId.value || !list) return null
    // [비회원으로 계속]을 고르면 이 시도의 다시 보내기도 비회원으로 보낸다 (#190)
    if (options.asGuest) asGuest = true
    const body = buildSubmitRequest(attemptId.value, list, answers.value, entry)
    if (!body) return null
    submitFailure.value = null
    isSending.value = true
    const isCurrent = () => !disposed && attemptId.value === body.attemptId
    try {
      // 로그인을 복원하는 중에 보내면 회원인데도 비회원 결과로 기록된다. 복원이 끝난 뒤 보낸다.
      // 비회원을 고른 시도는 로그인 상태를 따르지 않으므로 기다리지 않는다
      if (!asGuest) await auth.whenRestored()
      if (!isCurrent()) return null
      const result = await submission.mutateAsync({
        body,
        asGuest,
        memberAuthGeneration: asGuest ? undefined : options.memberAuthGeneration,
      })
      if (!isCurrent()) return null
      // 회원 결과는 계정에 덮어써졌다. 결과 페이지가 계정 결과를 다시 읽는다 (MVP-T06)
      if (result.resultId) keepGuestResult({ ...result, resultId: result.resultId })
      return result
    } catch (error) {
      if (!isCurrent()) return null
      if (error instanceof MemberAuthLostError) throw error
      submitFailure.value = toSubmitFailure(error)
      return null
    } finally {
      isSending.value = false
    }
  }

  return {
    attemptId,
    isGuestAttempt: () => asGuest,
    pause,
    resume,
    submit,
    restart,
    submitFailure,
    step,
    startError,
    retryQuestions: () => questions.refetch(),
    items,
    index,
    current,
    isLast,
    answers,
    isComplete,
    start,
    choose,
    back,
  }
}
