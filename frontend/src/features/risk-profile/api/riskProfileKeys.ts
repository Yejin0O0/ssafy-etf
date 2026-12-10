export const riskProfileKeys = {
  all: ['risk-profile'] as const,
  // 시도마다 문항을 한 번 받는다. 시도 ID가 다르면 다른 조회다 (MVP-T02)
  questions: (attemptId: string | null) =>
    [...riskProfileKeys.all, 'questions', attemptId] as const,
}
