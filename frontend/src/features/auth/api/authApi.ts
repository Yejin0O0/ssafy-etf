import type { components } from '@/shared/api/schema'
import { ApiError, apiPath, http } from '@/shared/api'
import {
  announceAuthSessionChange,
  getAuthSessionRevision,
  isAuthSessionRestoreBlocked,
  markAuthSessionChanged,
  withAuthSessionLock,
} from './authSession'

// 서버가 바꾼 쿠키는 남으므로 Access 응답이 폐기돼도 새 표식을 기록하고 다른 탭에 알린다.
function publishStaleAuthSuccess() {
  markAuthSessionChanged()
  announceAuthSessionChange()
}

export type PasswordResetRequest = components['schemas']['PasswordResetRequest']
export type PasswordResetRequestRequest = components['schemas']['PasswordResetRequestRequest']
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
    const res = await http.post(apiPath('post', '/api/v1/auth/signup'), request, {
      onStaleAuthSuccess: publishStaleAuthSuccess,
    })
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
      { params: { attemptId }, onStaleAuthSuccess: publishStaleAuthSuccess },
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
    const res = await http.post(apiPath('post', '/api/v1/auth/kakao/signup'), request, {
      onStaleAuthSuccess: publishStaleAuthSuccess,
    })
    markAuthSessionChanged()
    return res.data
  })
}

export async function login(request: LoginRequest): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const { data } = await http.post<AccessTokenResponse>(
      apiPath('post', '/api/v1/auth/login'),
      request,
      { onStaleAuthSuccess: publishStaleAuthSuccess },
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

/** 비밀번호 재설정 메일을 요청한다 (MVP-A04). 가입 여부와 관계없이 같은 202다 */
export async function requestPasswordReset(email: string): Promise<void> {
  const request: PasswordResetRequestRequest = { email }
  await http.post(apiPath('post', '/api/v1/auth/password-reset-requests'), request, {
    authIndependent: true,
  })
}

/** 링크의 증표로 비밀번호를 바꾼다 (MVP-A04). 로그인시키지 않으므로 인증 상태를 건드리지 않는다 */
export async function resetPassword(
  token: PasswordResetRequest['token'],
  newPassword: string,
): Promise<void> {
  const request: PasswordResetRequest = { token, newPassword }
  await http.post(apiPath('post', '/api/v1/auth/password-resets'), request, {
    authIndependent: true,
  })
}
