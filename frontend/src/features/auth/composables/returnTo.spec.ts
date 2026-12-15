import { beforeEach, describe, expect, it } from 'vitest'
import {
  afterLoginPath,
  allowedReturnPath,
  authPagePath,
  storeReturnTo,
  takeReturnTo,
} from './returnTo'

beforeEach(() => sessionStorage.clear())

describe('카카오에 다녀오는 동안의 돌아갈 곳', () => {
  it('보관한 돌아갈 곳을 한 번만 꺼낸다', () => {
    storeReturnTo('/me')

    expect(takeReturnTo()).toBe('/me')
    expect(takeReturnTo()).toBeNull()
  })

  it.each(['https://example.com', '//example.com', '/\\example.com', undefined])(
    '허용하지 않는 값은 보관하지 않고 앞의 값도 지운다: %s',
    (value) => {
      storeReturnTo('/me')
      storeReturnTo(value)

      expect(takeReturnTo()).toBeNull()
    },
  )

  it('저장소의 값이 바뀌어 있어도 허용하지 않는 주소는 돌려주지 않는다', () => {
    storeReturnTo('/me')
    sessionStorage.setItem(sessionStorage.key(0)!, 'https://example.com')

    expect(takeReturnTo()).toBeNull()
    expect(allowedReturnPath('/community?page=2')).toBe('/community?page=2')
  })
})

describe('돌아갈 곳으로 받는 주소 (MVP-A03)', () => {
  it.each([
    '/',
    '/etfs',
    '/etfs/069500?tab=info',
    '/me',
    '/community?tab=following&page=2',
    '/members/3#posts',
  ])('서비스 안의 경로는 받는다: %s', (value) => {
    expect(allowedReturnPath(value)).toBe(value)
  })

  it.each([
    'https://evil.example',
    'http://evil.example',
    '//evil.example',
    '/\\evil.example',
    '/\tevil.example',
    'javascript:alert(1)',
    'etfs',
    '',
    ['/me'],
    null,
    undefined,
    '/login',
    '/login?returnTo=/me',
    '/signup',
    '/signup/kakao?attemptId=1',
    '/auth/callback?attemptId=1',
    '/LoGiN',
    '/SIGNUP/kakao',
    '/AUTH/callback?attemptId=1',
    // 비밀번호 재설정 링크의 토큰을 다른 주소·기록에 옮기지 않는다
    '/password/reset?token=test-token',
    '/password/forgot',
  ])('서비스 밖 주소, 인증 화면, 문자열이 아닌 값은 버린다: %s', (value) => {
    expect(allowedReturnPath(value)).toBeNull()
  })
})

describe('돌아갈 곳을 이어 붙인 인증 화면 주소', () => {
  it('허용하는 돌아갈 곳은 인코딩해 붙인다', () => {
    expect(authPagePath('/login', '/etfs/069500?tab=info')).toBe(
      '/login?returnTo=%2Fetfs%2F069500%3Ftab%3Dinfo',
    )
  })

  it.each(['https://evil.example', '//evil.example', undefined, null])(
    '허용하지 않거나 없으면 붙이지 않는다: %s',
    (value) => {
      expect(authPagePath('/signup', value)).toBe('/signup')
    },
  )
})

describe('로그인·가입 뒤 갈 곳 (MVP-A03)', () => {
  it.each([
    [undefined, '/etfs'],
    [null, '/etfs'],
    ['/etfs/069500?tab=info', '/etfs/069500?tab=info'],
    ['/me', '/me'],
    ['https://example.com', '/etfs'],
    ['//example.com', '/etfs'],
    ['/login', '/etfs'],
  ])(
    '돌아갈 곳이 없거나 허용하지 않으면 랜딩을 거치지 않고 ETF 목록(/etfs)으로 간다: %s',
    (value, expected) => {
      expect(afterLoginPath(value)).toBe(expected)
    },
  )
})
