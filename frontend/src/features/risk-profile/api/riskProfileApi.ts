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

export async function submitRiskProfileResult(body: RiskProfileResultSubmitRequest) {
  const { data } = await http.post<RiskProfileResult>(
    apiPath('post', '/api/v1/risk-profiles/results'),
    body,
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
