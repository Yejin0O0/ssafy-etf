/** 조회 결과를 가르는 로그인 상태. 회원마다 목록이 달라 다른 로그인 상태의 결과를 재사용하지 않는다 */
export type InterestEtfAuth = { generation: number; isLoggedIn: boolean }

export const interestEtfKeys = {
  all: ['interestEtf'] as const,
  // 인증 세대를 키에 넣어, 로그아웃·계정 전환 뒤 이전 회원의 관심 ETF가 남지 않게 한다
  list: (auth: InterestEtfAuth) =>
    [
      ...interestEtfKeys.all,
      'list',
      auth.isLoggedIn ? 'member' : 'guest',
      auth.generation,
    ] as const,
}
