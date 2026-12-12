import type { RiskProfileResult } from './types'

// 제출 응답은 같은 탭에서 다음 완료 화면으로 한 번만 넘긴다. 새로고침이나 계정 전환에는 재사용하지 않는다.
let pending: { result: RiskProfileResult; generation: number } | null = null

export function rememberMemberSubmission(result: RiskProfileResult, generation: number) {
  pending = { result, generation }
}

export function takeMemberSubmission(generation: number): RiskProfileResult | null {
  const submission = pending
  pending = null
  return submission?.generation === generation ? submission.result : null
}
