import { describe, expect, it } from 'vitest'
import { pickResultSource } from './resultSource'

// /test/result가 어느 결과를 보여 줄지 진입마다 정한다 (MVP-T06, MVP-T12 보충 5, routes.md /test/result)
describe('pickResultSource', () => {
  it.each([
    [{ view: 'account', hasGuestResult: true }],
    [{ view: 'account', hasGuestResult: false }],
    [{ view: undefined, hasGuestResult: true }],
    [{ view: undefined, hasGuestResult: false }],
  ])('비회원은 view=account가 있어도 탭의 비회원 결과를 고른다 (%o)', (entry) => {
    expect(pickResultSource({ isLoggedIn: false, ...entry })).toBe('guest')
  })

  it('회원이 view=account로 오면 탭에 비회원 결과가 있어도 계정 결과를 고른다', () => {
    expect(pickResultSource({ isLoggedIn: true, view: 'account', hasGuestResult: true })).toBe(
      'account',
    )
  })

  it('회원이 쿼리 없이 오고 탭에 비회원 결과가 있으면 저장되지 않은 비회원 결과를 고른다', () => {
    expect(pickResultSource({ isLoggedIn: true, view: undefined, hasGuestResult: true })).toBe(
      'unsavedGuest',
    )
  })

  it('회원이 쿼리 없이 오고 탭에 비회원 결과가 없으면 계정 결과를 고른다', () => {
    expect(pickResultSource({ isLoggedIn: true, view: undefined, hasGuestResult: false })).toBe(
      'account',
    )
  })

  it('view 값이 account가 아니면 쿼리 없이 온 것과 같다', () => {
    expect(pickResultSource({ isLoggedIn: true, view: 'other', hasGuestResult: true })).toBe(
      'unsavedGuest',
    )
  })
})
