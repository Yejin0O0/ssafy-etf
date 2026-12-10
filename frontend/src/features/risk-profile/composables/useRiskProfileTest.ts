import { computed, ref } from 'vue'
import { useRiskProfileQuestions } from '../api/useRiskProfileQuestions'

export type TestStep = 'start' | 'loading' | 'question'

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

  const step = computed<TestStep>(() => {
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

  return {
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
