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

/**
 * 비회원 결과와 서버가 준 resultId (ADR 0018). 결과 이전을 서버가 확정 거부하면 resultId만 null이 되고
 * 결과는 화면에 쓰도록 남는다 (MVP-T12 보충)
 */
export type GuestRiskProfileResult = RiskProfileResult & { resultId: string | null }
/** 계정에 저장된 결과를 이전할 때 보내는 값. 결과 값은 없다 (MVP-T12) */
export type RiskProfileClaimRequest = components['schemas']['RiskProfileClaimRequest']
