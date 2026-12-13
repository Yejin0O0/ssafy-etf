import { computed, toValue, type MaybeRef } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError } from '@/shared/api'
import { fetchMyRiskProfileResult } from './riskProfileApi'
import { riskProfileKeys } from './riskProfileKeys'

/** 계정에 결과가 없다는 404. 오류가 아니라 '결과 없음'이다 (MVP-T06). MEMBER_NOT_FOUND와는 코드로 가른다 */
export function isNoResult(error: unknown) {
  return error instanceof ApiError && error.code === 'RISK_PROFILE_RESULT_NOT_FOUND'
}

/**
 * 계정에 저장된 최신 결과 (MVP-T06). 로그인한 회원만, enabled일 때만 조회한다.
 * 다른 탭에서 다시 했을 수 있으니 화면에 들어올 때마다 새로 읽는다(gcTime 0)
 */
export function useMyRiskProfileResult(
  enabled: MaybeRef<boolean> = true,
  /** false면 실패해도 저절로 다시 부르지 않는다. 화면이 직접 다시 시도를 안내할 때 쓴다 */
  { retry }: { retry?: false } = {},
) {
  const auth = useAuthStore()
  return useQuery({
    queryKey: computed(() => riskProfileKeys.myResult(auth.generation)),
    queryFn: ({ signal }) => fetchMyRiskProfileResult(signal),
    enabled: computed(() => auth.isLoggedIn && toValue(enabled)),
    gcTime: 0,
    refetchOnWindowFocus: false,
    ...(retry === false ? { retry } : {}),
  })
}
