import { useMutation } from '@tanstack/vue-query'
import { claimGuestRiskProfileResult } from './riskProfileApi'

/** 결과 이전 (MVP-T12 보충). 성공·실패 뒤 처리는 저장 선택창이 한다 */
export function useClaimGuestResult() {
  return useMutation({ mutationFn: claimGuestRiskProfileResult })
}
