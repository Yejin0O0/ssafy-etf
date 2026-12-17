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

  it('상장폐지 ETF의 평가 거절은 정해진 문구를 보여준다 (MVP-D08)', () => {
    expect(getErrorMessage(new ApiError(409, 'ETF_DELISTED', []))).toBe(
      '상장폐지된 ETF는 평가할 수 없어요',
    )
  })

  it('자연어 검색의 해석이 바뀌면 검색 결과가 바뀌었다고 안내한다 (MVP-L10)', () => {
    expect(getErrorMessage(new ApiError(409, 'ETF_SEARCH_INTERPRETATION_CHANGED', []))).toBe(
      '검색 결과가 바뀌었어요',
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

  it('탈퇴 확인 잠금은 정해진 문구를 보여준다 (MVP-A06)', () => {
    expect(getErrorMessage(new ApiError(429, 'MEMBER_WITHDRAWAL_LOCKED', []))).toBe(
      '비밀번호를 여러 번 틀렸어요. 10분 뒤 다시 시도해 주세요',
    )
  })

  it('재발급 재시도를 소진하면 다시 로그인을 안내한다', () => {
    expect(getErrorMessage(new ApiError(401, 'AUTH_REFRESH_RETRY', []))).toBe(
      '로그인이 끝났어요. 다시 로그인해 주세요.',
    )
  })

  it('이메일 인증 코드와 인증 증표는 정해진 문구를 보여준다 (MVP-A01)', () => {
    expect(getErrorMessage(new ApiError(400, 'AUTH_VERIFICATION_CODE_MISMATCH', []))).toBe(
      '코드가 맞지 않아요',
    )
    expect(getErrorMessage(new ApiError(410, 'AUTH_VERIFICATION_CODE_EXPIRED', []))).toBe(
      '코드를 다시 받아 주세요',
    )
    expect(getErrorMessage(new ApiError(410, 'AUTH_VERIFICATION_PROOF_EXPIRED', []))).toBe(
      '이메일 인증을 다시 해 주세요',
    )
    expect(getErrorMessage(new ApiError(409, 'MEMBER_EMAIL_DUPLICATED', []))).toBe(
      '이미 가입한 이메일이에요',
    )
  })

  it('자기 자신 팔로우는 정해진 문구를 보여준다 (MVP-C18)', () => {
    expect(getErrorMessage(new ApiError(400, 'FOLLOW_SELF_NOT_ALLOWED', []))).toBe(
      '자기 자신은 팔로우할 수 없어요',
    )
  })

  it('회원 페이지·팔로우에서 대상 회원이 없으면 재로그인이 아니라 찾을 수 없다고 안내한다 (MVP-C17~C19)', () => {
    const notFound = new ApiError(404, 'MEMBER_NOT_FOUND', [])

    expect(getErrorMessage(notFound, 'memberPage')).toBe('찾을 수 없는 회원이에요')
    // 내 정보(MVP-A05)처럼 문맥이 없으면 다시 로그인을 안내한다
    expect(getErrorMessage(notFound)).toBe('회원 정보를 찾을 수 없어요. 다시 로그인해 주세요.')
    // 문맥 표에 없는 코드는 공통 표를 쓴다
    expect(getErrorMessage(new ApiError(400, 'FOLLOW_SELF_NOT_ALLOWED', []), 'memberPage')).toBe(
      '자기 자신은 팔로우할 수 없어요',
    )
  })

  it('표에 없는 코드는 기본 메시지를 보여준다', () => {
    expect(getErrorMessage(new ApiError(500, 'SOMETHING_NEW', []))).toBe(DEFAULT_ERROR_MESSAGE)
  })
})
