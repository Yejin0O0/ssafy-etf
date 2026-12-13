import { onScopeDispose } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/useAuthStore'

let deferredForTestSubmission = 0

/** 회원 제출 복구가 끝날 때까지 계정 전환 이동을 유예한다. */
export function deferAccountSwitchNavigationForTestSubmission(): () => void {
  deferredForTestSubmission++
  return () => {
    deferredForTestSubmission--
  }
}

/**
 * 다른 탭의 로그인으로 다른 계정이 되면 새 계정의 기본 목록으로 간다 (MVP-A02).
 * 이전 계정의 조회 캐시는 인증 세대가 바뀔 때 main.ts가 비운다.
 */
export function useAccountSwitchNavigation() {
  const auth = useAuthStore()
  const router = useRouter()
  onScopeDispose(
    auth.onAccountSwitch(() => {
      if (deferredForTestSubmission > 0 && router.currentRoute.value.path === '/test') return
      void router.push('/etfs')
    }),
  )
}
