import { computed, ref } from 'vue'
import { useRiskProfileQuestions } from '../api/useRiskProfileQuestions'
import { useSubmitRiskProfileResult } from '../api/useSubmitRiskProfileResult'
import { saveGuestResult } from '../guestResultStorage'
import { buildSubmitRequest } from '../submitRequest'
import type { RiskProfileResult } from '../types'

export type TestStep = 'start' | 'loading' | 'question' | 'submitting'

/**
 * 투자 스타일 테스트 한 시도의 흐름 (MVP-T01~T04). 화면을 떠나면 상태를 버린다(이어하기 없음)
 */
export function useRiskProfileTest() {
  const attemptId = ref<string | null>(null)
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

  const step = computed<TestStep>(() => {
    if (submission.isPending.value) return 'submitting'
    if (attemptId.value === null || questions.isError.value) return 'start'
    if (!questions.data.value) return 'loading'
    return 'question'
  })
  const startError = computed(() =>
    questions.isError.value ? '문항을 불러오지 못했어요. 잠시 후 다시 시작해 주세요.' : '',
  )

  // [시작하기]를 누를 때마다 새 시도다 (MVP-T04 보충)
  function start() {
    attemptId.value = crypto.randomUUID()
    index.value = 0
    answers.value = {}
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
   * 회원 결과(resultId 없음)는 계정에 저장되므로 탭에 넣지 않는다
   */
  async function submit(): Promise<RiskProfileResult | null> {
    const list = questions.data.value
    if (!attemptId.value || !list) return null
    const body = buildSubmitRequest(attemptId.value, list, answers.value)
    if (!body) return null
    const result = await submission.mutateAsync(body)
    if (result.resultId) saveGuestResult({ ...result, resultId: result.resultId })
    return result
  }

  return {
    submit,
    step,
    startError,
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
