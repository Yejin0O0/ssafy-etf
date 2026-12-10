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
  }

  return { step, startError, items, index, current, start }
}
