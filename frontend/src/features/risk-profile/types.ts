import type { components } from '@/shared/api/schema'

export type RiskProfileQuestionList = components['schemas']['RiskProfileQuestionListResponse']
export type RiskProfileQuestion = components['schemas']['RiskProfileQuestionItem']
export type RiskProfileAnswer = components['schemas']['RiskProfileAnswer']
export type RiskProfileResultSubmitRequest = components['schemas']['RiskProfileResultSubmitRequest']
export type RiskProfileResult = components['schemas']['RiskProfileResultResponse']
export type RiskProfileAxis = components['schemas']['RiskProfileAxisItem']
/** 계정에 저장된 최신 결과 (MVP-T06). 문항 버전이 바뀌었으면 questionVersionChanged가 true이고 근거가 null이다 */
export type RiskProfileMemberResult = components['schemas']['RiskProfileMemberResultResponse']
export type RiskProfileEventRequest = components['schemas']['RiskProfileEventRequest']

/** 비회원 결과. 서버가 준 resultId가 반드시 있다 (ADR 0018) */
export type GuestRiskProfileResult = RiskProfileResult & { resultId: string }
