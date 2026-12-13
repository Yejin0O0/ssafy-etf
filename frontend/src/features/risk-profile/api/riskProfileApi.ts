import { apiPath, http } from '@/shared/api'
import type {
  RiskProfileMemberResult,
  RiskProfileQuestionList,
  RiskProfileResult,
  RiskProfileResultSubmitRequest,
} from '../types'

export async function fetchRiskProfileQuestions(signal?: AbortSignal) {
  const { data } = await http.get<RiskProfileQuestionList>(
    apiPath('get', '/api/v1/risk-profiles/questions'),
    { signal },
  )
  return data
}

/** 보낼 결과와 저장 범위. asGuest면 로그인 상태와 상관없이 토큰을 싣지 않아 비회원 결과로 저장된다 */
export type RiskProfileResultSubmission = {
  body: RiskProfileResultSubmitRequest
  asGuest?: boolean
}

export async function submitRiskProfileResult({ body, asGuest }: RiskProfileResultSubmission) {
  const { data } = await http.post<RiskProfileResult>(
    apiPath('post', '/api/v1/risk-profiles/results'),
    body,
    asGuest ? { authIndependent: true, skipAuthRefresh: true } : undefined,
  )
  return data
}

export async function fetchMyRiskProfileResult(signal?: AbortSignal) {
  const { data } = await http.get<RiskProfileMemberResult>(
    apiPath('get', '/api/v1/members/me/risk-profile-result'),
    { signal },
  )
  return data
}
