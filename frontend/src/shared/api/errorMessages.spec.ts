import { describe, expect, it } from 'vitest'

import { DEFAULT_ERROR_MESSAGE, getErrorMessage } from './errorMessages'
import { ApiError, NetworkError } from './errors'

describe('getErrorMessage', () => {
  it('네트워크 끊김과 시간 초과를 서버 오류와 다르게 안내한다', () => {
    const offline = getErrorMessage(new NetworkError('offline'))
    const timeout = getErrorMessage(new NetworkError('timeout'))

    expect(offline).not.toBe(DEFAULT_ERROR_MESSAGE)
    expect(timeout).not.toBe(DEFAULT_ERROR_MESSAGE)
    expect(offline).not.toBe(timeout)
  })

  it('회원·로그인 토큰 오류 코드는 정해진 안내 문구를 보여준다', () => {
    expect(getErrorMessage(new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', []))).toBe(
      '이미 쓰는 닉네임이에요.',
    )
    expect(getErrorMessage(new ApiError(401, 'AUTH_REFRESH_REUSED', []))).not.toBe(
      DEFAULT_ERROR_MESSAGE,
    )
  })

  it('로그인 실패와 로그인 잠금은 정해진 문구를 보여준다 (MVP-A02)', () => {
    expect(getErrorMessage(new ApiError(401, 'AUTH_LOGIN_FAILED', []))).toBe(
      '이메일 또는 비밀번호가 맞지 않아요',
    )
    expect(getErrorMessage(new ApiError(429, 'AUTH_LOGIN_LOCKED', []))).toBe(
      '로그인 시도가 많아요. 10분 뒤 다시 시도해 주세요',
    )
  })

  it('표에 없는 코드는 기본 메시지를 보여준다', () => {
    expect(getErrorMessage(new ApiError(500, 'SOMETHING_NEW', []))).toBe(DEFAULT_ERROR_MESSAGE)
  })
})
