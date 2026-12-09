import { afterEach, describe, expect, it, vi } from 'vitest'
import { http } from '@/shared/api'
import { loginWithKakao, refreshAccessToken, signupWithKakao } from './authApi'

afterEach(() => {
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('Web Locks 미지원 환경의 카카오 인증', () => {
  it('다른 탭의 재발급 응답이 늦게 와도 카카오 로그인 요청을 보내지 않는다', async () => {
    vi.stubGlobal('navigator', {})
    let finish!: (value: unknown) => void
    const post = vi.spyOn(http, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const refresh = refreshAccessToken()
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    await expect(loginWithKakao('attempt-b')).rejects.toMatchObject({
      code: 'AUTH_KAKAO_UNSUPPORTED_BROWSER',
    })
    expect(post).toHaveBeenCalledTimes(1)
    expect(post.mock.calls[0]?.[0]).toBe('/api/v1/auth/refresh')
    finish({ data: { accessToken: 'account-a' } })
    await refresh
  })

  it('카카오 가입도 인증 쿠키를 발급하지 않는다', async () => {
    vi.stubGlobal('navigator', {})
    const post = vi.spyOn(http, 'post')
    await expect(
      signupWithKakao({
        signupAttemptId: 'a',
        nickname: '테스트',
        agreedToTerms: true,
        agreedToPrivacy: true,
        agreedToAge14: true,
      }),
    ).rejects.toMatchObject({ code: 'AUTH_KAKAO_UNSUPPORTED_BROWSER' })
    expect(post).not.toHaveBeenCalled()
  })
})
