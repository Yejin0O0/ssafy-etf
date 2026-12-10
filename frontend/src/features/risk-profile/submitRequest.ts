import type { RiskProfileQuestionList, RiskProfileResultSubmitRequest } from './types'

/**
 * 제출 본문 (MVP-T04 보충). 받은 문항 순서대로 답을 담고 진입 경로는 홈이다.
 * 답하지 않은 문항이 있으면 만들지 않는다(전 문항 필수, MVP-T03)
 */
export function buildSubmitRequest(
  attemptId: string,
  list: RiskProfileQuestionList,
  answers: Record<string, string>,
): RiskProfileResultSubmitRequest | null {
  const picked = list.items.map((q) => ({
    questionId: q.questionId,
    optionId: answers[q.questionId],
  }))
  if (picked.some((a) => !a.optionId)) return null
  return {
    attemptId,
    questionVersion: list.questionVersion,
    answers: picked as RiskProfileResultSubmitRequest['answers'],
    entryPath: 'home',
  }
}
