/**
 * 전역 헤더 메뉴 (MVP-H03, 'ETF 비교'는 CMP-01). 모든 화면이 같은 4개를 쓴다.
 * 처음 온 사용자가 테스트부터 하도록 투자 스타일 테스트를 맨 앞에 두고 강조(`emphasis`)한다
 */
export const HEADER_NAV = [
  { to: '/test', label: '투자 스타일 테스트', emphasis: true },
  { to: '/etfs', label: 'ETF 둘러보기', emphasis: false },
  { to: '/compare', label: 'ETF 비교', emphasis: false },
  { to: '/community', label: '커뮤니티', emphasis: false },
] as const

export type HeaderNavPath = (typeof HEADER_NAV)[number]['to']

// 메뉴마다 활성으로 볼 경로의 첫 구간. ETF 상세(`/etf/*`)는 ETF 둘러보기에 속한다. 라우터처럼 대소문자를 가리지 않는다
const SECTIONS: { path: HeaderNavPath; pattern: RegExp }[] = [
  { path: '/etfs', pattern: /^\/(etfs(\/|$)|etf\/)/i },
  { path: '/compare', pattern: /^\/compare(\/|$)/i },
  { path: '/test', pattern: /^\/test(\/|$)/i },
  { path: '/community', pattern: /^\/community(\/|$)/i },
]

/** 현재 라우트 경로(`route.path`)에 맞는 메뉴. 랜딩·로그인·내 정보 등은 어느 메뉴에도 속하지 않는다 */
export function activeHeaderNav(path: string): HeaderNavPath | null {
  return SECTIONS.find(({ pattern }) => pattern.test(path))?.path ?? null
}
