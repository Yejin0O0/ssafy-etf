import type { components } from '@/shared/api/schema'
import { ApiError, apiPath, http } from '@/shared/api'
import {
  getAuthSessionRevision,
  isAuthSessionRestoreBlocked,
  markAuthSessionChanged,
  withAuthSessionLock,
} from './authSession'

export type SignupRequest = components['schemas']['SignupRequest']
export type LoginRequest = components['schemas']['LoginRequest']
export type KakaoSignupRequest = components['schemas']['KakaoSignupRequest']
export type AccessTokenResponse = components['schemas']['AccessTokenResponse']
export type KakaoPendingSignupResponse = components['schemas']['KakaoPendingSignupResponse']
export type EmailVerificationSentResponse = components['schemas']['EmailVerificationSentResponse']
export type VerificationProofResponse = components['schemas']['VerificationProofResponse']
export type NicknameAvailabilityResponse = components['schemas']['NicknameAvailabilityResponse']

export async function sendEmailVerification(email: string): Promise<EmailVerificationSentResponse> {
  const res = await http.post(apiPath('post', '/api/v1/auth/email-verifications'), { email })
  return res.data
}

export async function confirmEmailVerification(
  email: string,
  code: string,
): Promise<VerificationProofResponse> {
  const res = await http.post(apiPath('post', '/api/v1/auth/email-verifications/confirm'), {
    email,
    code,
  })
  return res.data
}

export async function checkNicknameAvailability(
  nickname: string,
  signal?: AbortSignal,
): Promise<NicknameAvailabilityResponse> {
  const res = await http.get(apiPath('get', '/api/v1/auth/nicknames/availability'), {
    params: { nickname },
    signal,
  })
  return res.data
}

export async function signup(request: SignupRequest): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const res = await http.post(apiPath('post', '/api/v1/auth/signup'), request)
    markAuthSessionChanged()
    return res.data
  })
}

function requireCrossTabLock() {
  if (!navigator.locks) throw new ApiError(0, 'AUTH_KAKAO_UNSUPPORTED_BROWSER', [])
}

/** 콜백의 로그인용 쿠키를 토큰으로 바꾼다. Refresh 쿠키가 바뀌므로 재발급과 겹치지 않게 잠근다 */
export async function loginWithKakao(attemptId: string): Promise<AccessTokenResponse> {
  requireCrossTabLock()
  return withAuthSessionLock(async () => {
    const { data } = await http.post<AccessTokenResponse>(
      apiPath('post', '/api/v1/auth/kakao/login'),
      undefined,
      { params: { attemptId } },
    )
    markAuthSessionChanged()
    return data
  })
}

export async function checkKakaoSignup(attemptId: string): Promise<KakaoPendingSignupResponse> {
  const { data } = await http.get<KakaoPendingSignupResponse>(
    apiPath('get', '/api/v1/auth/kakao/signup'),
    { params: { attemptId } },
  )
  return data
}

export async function signupWithKakao(request: KakaoSignupRequest): Promise<AccessTokenResponse> {
  requireCrossTabLock()
  return withAuthSessionLock(async () => {
    const res = await http.post(apiPath('post', '/api/v1/auth/kakao/signup'), request)
    markAuthSessionChanged()
    return res.data
  })
}

export async function login(request: LoginRequest): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const { data } = await http.post<AccessTokenResponse>(
      apiPath('post', '/api/v1/auth/login'),
      request,
    )
    markAuthSessionChanged()
    return data
  })
}

/** 로그인 묶음을 끝내고 Refresh 쿠키를 만료시킨다. 쿠키가 바뀌므로 부르는 쪽(useLogout)이 세션 잠금 안에서 부른다 */
export async function logout(): Promise<void> {
  await http.post(apiPath('post', '/api/v1/auth/logout'), undefined, { skipAuthRefresh: true })
}

export async function refreshAccessToken(
  onSessionRevision?: (revision: string) => void,
): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    if (isAuthSessionRestoreBlocked()) throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
    const { data } = await http.post<AccessTokenResponse>(apiPath('post', '/api/v1/auth/refresh'))
    if (isAuthSessionRestoreBlocked()) throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
    // 다음 로그인에 잠금을 넘기기 전에 이 응답의 쿠키와 연결된 표식을 확보한다.
    onSessionRevision?.(getAuthSessionRevision())
    return data
  })
}
