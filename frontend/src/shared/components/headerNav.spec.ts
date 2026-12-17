import { describe, expect, it } from 'vitest'

import { activeHeaderNav, HEADER_NAV } from './headerNav'

// 전역 헤더 메뉴의 활성 상태는 라우트 경로로 정한다 (MVP-H03, CMP-01)
describe('activeHeaderNav (경로에 맞는 헤더 메뉴)', () => {
  it('메뉴는 ETF 둘러보기·ETF 비교·투자 스타일 테스트·커뮤니티 4개다', () => {
    expect(HEADER_NAV).toEqual([
      { to: '/etfs', label: 'ETF 둘러보기' },
      { to: '/compare', label: 'ETF 비교' },
      { to: '/test', label: '투자 스타일 테스트' },
      { to: '/community', label: '커뮤니티' },
    ])
  })

  it.each(['/etfs', '/etf/0001'])('%s에서는 ETF 둘러보기가 활성이다', (path) => {
    expect(activeHeaderNav(path)).toBe('/etfs')
  })

  it.each(['/compare', '/compare/'])('%s에서는 ETF 비교가 활성이다', (path) => {
    expect(activeHeaderNav(path)).toBe('/compare')
  })

  it.each(['/test', '/test/result', '/test/shared/AB12'])(
    '%s에서는 투자 스타일 테스트가 활성이다',
    (path) => {
      expect(activeHeaderNav(path)).toBe('/test')
    },
  )

  it.each(['/community', '/community/12', '/community/new', '/community/12/edit'])(
    '%s에서는 커뮤니티가 활성이다',
    (path) => {
      expect(activeHeaderNav(path)).toBe('/community')
    },
  )

  it.each([
    '/',
    '/login',
    '/signup',
    '/signup/kakao',
    '/me',
    '/members/7',
    '/members/7/followers',
    '/password/forgot',
    '/auth/callback',
  ])('%s에서는 어느 메뉴도 활성이 아니다', (path) => {
    expect(activeHeaderNav(path)).toBeNull()
  })

  it.each(['/ETFS', '/Etf/0001', '/Compare', '/Community/12'])(
    '라우터처럼 대소문자를 가리지 않는다: %s',
    (path) => {
      expect(activeHeaderNav(path)).not.toBeNull()
    },
  )

  it.each(['/etfsx', '/comparex', '/tests', '/etf', '/communityx'])(
    '앞부분만 같은 %s는 활성으로 보지 않는다',
    (path) => {
      expect(activeHeaderNav(path)).toBeNull()
    },
  )
})
