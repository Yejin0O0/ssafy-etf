export const riskProfileKeys = {
  all: ['risk-profile'] as const,
  // 시도마다 문항을 한 번 받는다. 시도 ID가 다르면 다른 조회다 (MVP-T02)
  questions: (attemptId: string | null) =>
    [...riskProfileKeys.all, 'questions', attemptId] as const,
  // 계정 결과는 로그인 세대마다 따로 둔다. 다른 계정의 결과를 잠깐이라도 보여 주지 않는다 (MVP-T06)
  myResult: (generation: number) => [...riskProfileKeys.all, 'my-result', generation] as const,
}
