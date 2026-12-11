import { describe, expect, it } from 'vitest'

import { getSignupFormErrors, isValidPassword, type SignupForm } from './signupRules'

const EMAIL = 'user@example.com'

// MVP-A01 비밀번호 규칙. 서버(PasswordRule)와 같은 규칙을 화면에서도 확인한다
describe('isValidPassword', () => {
  it('영문과 숫자를 넣은 8자와 64자 비밀번호는 통과한다', () => {
    expect(isValidPassword('abcd1234', EMAIL)).toBe(true)
    expect(isValidPassword('a1'.repeat(32), EMAIL)).toBe(true)
  })

  it('특수문자는 있어도 되고 없어도 된다', () => {
    expect(isValidPassword('abc!1234', EMAIL)).toBe(true)
  })

  it('7자와 65자 비밀번호는 거절한다', () => {
    expect(isValidPassword('abc1234', EMAIL)).toBe(false)
    expect(isValidPassword('a1'.repeat(32) + 'a', EMAIL)).toBe(false)
  })

  it('숫자만 또는 영문만 쓴 비밀번호는 거절한다', () => {
    expect(isValidPassword('12345678', EMAIL)).toBe(false)
    expect(isValidPassword('abcdefgh', EMAIL)).toBe(false)
  })

  it('이메일과 같은 비밀번호는 영문 대소문자를 무시하고 거절한다', () => {
    expect(isValidPassword('user1@example.com', 'user1@example.com')).toBe(false)
    expect(isValidPassword('User1@Example.COM', 'user1@example.com')).toBe(false)
  })
})

describe('getSignupFormErrors', () => {
  const ready: SignupForm = {
    email: EMAIL,
    verificationProof: 'proof',
    password: 'password1!',
    passwordConfirm: 'password1!',
    isNicknameAvailable: true,
    agreedToTerms: true,
    agreedToPrivacy: true,
    agreedToAge14: true,
  }

  it('모든 값이 맞으면 오류가 없고 가입할 수 있다', () => {
    expect(getSignupFormErrors(ready)).toEqual({ canSubmit: true })
  })

  it('비밀번호 규칙에 맞지 않으면 오류를 보여주고 가입할 수 없다', () => {
    const errors = getSignupFormErrors({
      ...ready,
      password: 'abc1234',
      passwordConfirm: 'abc1234',
    })
    expect(errors.password).toBe('8~64자(UTF-8 72바이트 이하), 영문과 숫자를 함께 넣어 주세요')
    expect(errors.canSubmit).toBe(false)
  })

  it('이메일과 같은 비밀번호는 따로 안내하고 가입할 수 없다', () => {
    const errors = getSignupFormErrors({
      ...ready,
      password: 'user@example.com1',
      email: 'user@example.com1',
    })
    expect(errors.password).toBe('이메일과 다른 비밀번호를 써 주세요')
    expect(errors.canSubmit).toBe(false)
  })

  it('비밀번호와 비밀번호 확인이 다르면 오류를 보여주고 가입할 수 없다', () => {
    const errors = getSignupFormErrors({ ...ready, passwordConfirm: 'password2!' })
    expect(errors.passwordConfirm).toBe('비밀번호가 같지 않아요')
    expect(errors.canSubmit).toBe(false)
  })

  it('아직 입력하지 않은 비밀번호에는 오류를 보여주지 않지만 가입할 수 없다', () => {
    const errors = getSignupFormErrors({ ...ready, password: '', passwordConfirm: '' })
    expect(errors.password).toBeUndefined()
    expect(errors.passwordConfirm).toBeUndefined()
    expect(errors.canSubmit).toBe(false)
  })

  it.each(['agreedToTerms', 'agreedToPrivacy', 'agreedToAge14'] as const)(
    '필수 동의 %s가 빠지면 가입할 수 없다',
    (consent) => {
      expect(getSignupFormErrors({ ...ready, [consent]: false }).canSubmit).toBe(false)
    },
  )

  it('이메일 인증을 마치지 않았거나 닉네임을 쓸 수 없으면 가입할 수 없다', () => {
    expect(getSignupFormErrors({ ...ready, verificationProof: null }).canSubmit).toBe(false)
    expect(getSignupFormErrors({ ...ready, isNicknameAvailable: false }).canSubmit).toBe(false)
  })
})

it('UTF-8 72바이트의 한글과 이모지는 허용하고 73바이트부터 거절한다', () => {
  expect(isValidPassword('a1b' + '가'.repeat(23), 'user@example.com')).toBe(true)
  expect(isValidPassword('a1bc' + '가'.repeat(23), 'user@example.com')).toBe(false)
  expect(isValidPassword('a1bc' + '😀'.repeat(17), 'user@example.com')).toBe(true)
  expect(isValidPassword('a1bcd' + '😀'.repeat(17), 'user@example.com')).toBe(false)
})
