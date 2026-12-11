import { useMutation } from '@tanstack/vue-query'
import { submitRiskProfileResult } from './riskProfileApi'

// 제출은 자동으로 다시 보내지 않는다. 응답을 못 받으면 사용자가 [다시 보내기]로 같은 본문을 보낸다
export function useSubmitRiskProfileResult() {
  return useMutation({ mutationFn: submitRiskProfileResult, retry: false })
}
