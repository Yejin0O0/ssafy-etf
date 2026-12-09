import type { components } from '@/shared/api/schema'
import { apiPath, http } from '@/shared/api'
import { withAuthSessionLock } from './authSession'

export type SignupRequest = components['schemas']['SignupRequest']
export type LoginRequest = components['schemas']['LoginRequest']
export type KakaoSignupRequest = components['schemas']['KakaoSignupRequest']
export type AccessTokenResponse = components['schemas']['AccessTokenResponse']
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
    return res.data
  })
}

export async function checkKakaoSignup(): Promise<void> {
  await http.get(apiPath('get', '/api/v1/auth/kakao/signup'))
}

export async function signupWithKakao(request: KakaoSignupRequest): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const res = await http.post(apiPath('post', '/api/v1/auth/kakao/signup'), request)
    return res.data
  })
}

export async function login(request: LoginRequest): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const { data } = await http.post<AccessTokenResponse>(
      apiPath('post', '/api/v1/auth/login'),
      request,
    )
    return data
  })
}

export async function refreshAccessToken(): Promise<AccessTokenResponse> {
  return withAuthSessionLock(async () => {
    const { data } = await http.post<AccessTokenResponse>(apiPath('post', '/api/v1/auth/refresh'))
    return data
  })
}
