import type { components } from '@/shared/api/schema'

export type RiskProfileQuestionList = components['schemas']['RiskProfileQuestionListResponse']
export type RiskProfileQuestion = components['schemas']['RiskProfileQuestionItem']
export type RiskProfileAnswer = components['schemas']['RiskProfileAnswer']
export type RiskProfileResultSubmitRequest = components['schemas']['RiskProfileResultSubmitRequest']
export type RiskProfileResult = components['schemas']['RiskProfileResultResponse']
export type RiskProfileAxis = components['schemas']['RiskProfileAxisItem']
export type RiskProfileEventRequest = components['schemas']['RiskProfileEventRequest']

/** 비회원 결과. 서버가 준 resultId가 반드시 있다 (ADR 0018) */
export type GuestRiskProfileResult = RiskProfileResult & { resultId: string }
