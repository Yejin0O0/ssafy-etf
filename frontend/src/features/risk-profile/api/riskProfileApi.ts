import { apiPath, http } from '@/shared/api'
import type {
  RiskProfileClaimRequest,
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

/** 결과 이전 (MVP-T12 보충). resultId와 확인한 계정 결과 버전만 보낸다. 성공하면 이전한 뒤 계정 결과를 받는다 */
export async function claimGuestRiskProfileResult({
  body,
  memberAuthGeneration,
}: {
  body: RiskProfileClaimRequest
  memberAuthGeneration: number
}) {
  const { data } = await http.post<RiskProfileMemberResult>(
    apiPath('post', '/api/v1/members/me/risk-profile-result/claim'),
    body,
    { memberAuthGeneration },
  )
  return data
}
