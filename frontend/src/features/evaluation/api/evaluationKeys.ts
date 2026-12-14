/** 조회 결과를 가르는 로그인 상태. 내 평가가 섞여 있어 다른 로그인 상태의 결과를 재사용하지 않는다 */
export type EvaluationAuth = { generation: number; isLoggedIn: boolean }

export const evaluationKeys = {
  all: ['evaluation'] as const,
  ratings: () => [...evaluationKeys.all, 'rating'] as const,
  // 인증 세대와 로그인 여부를 키에 넣어, 로그아웃·계정 전환 뒤 이전 회원의 '내 평가'가 남지 않게 한다
  rating: (ticker: string, auth: EvaluationAuth) =>
    [
      ...evaluationKeys.ratings(),
      ticker,
      auth.isLoggedIn ? 'member' : 'guest',
      auth.generation,
    ] as const,
}
