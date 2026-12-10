import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { useRouter } from 'vue-router'
import { ApiError, isRequestCanceled, NetworkError } from '@/shared/api'
import { useAuthStore } from '../stores/useAuthStore'
import { logout as logoutSession } from './authApi'
import { blockAuthSessionRestore, getAuthSessionRevision, withAuthSessionLock } from './authSession'

/**
 * 로그아웃 (MVP-A02). 서버가 로그인 묶음을 끝내고 Refresh 쿠키를 만료시킨다.
 * 서버 호출이 실패해도 이 브라우저는 비회원 상태로 돌린다: Access 토큰을 버리고, 회원 조회 캐시를 지우고, 메인 화면으로 간다.
 * 카카오 계정의 카카오 쪽 로그아웃은 하지 않는다.
 */
export function useLogout() {
  const auth = useAuthStore()
  const queries = useQueryClient()
  const router = useRouter()
  return useMutation({
    mutationFn: async () => {
      const localSessionVersion = auth.localSessionVersion
      const revision = auth.sessionRevision
      const isCurrentSession = () =>
        localSessionVersion === auth.localSessionVersion && revision === getAuthSessionRevision()
      // Refresh 쿠키를 바꾸는 다른 로그인·재발급과 겹치지 않게 잠그고, 그사이 인증이 바뀌었으면 새 로그인을 건드리지 않는다
      const loggedOutGeneration = await withAuthSessionLock(async () => {
        if (!isCurrentSession()) return
        // 알림이 세대를 바꾸기 전에 사용자가 끝낸 로그인의 자동 복원을 막는다.
        blockAuthSessionRestore(revision)
        try {
          await logoutSession()
        } catch (error) {
          // 서버 묶음을 끝내지 못해도 화면은 비회원으로 돌린다. 예상하지 못한 오류만 남긴다 (FE 컨벤션 8절)
          if (
            !(error instanceof ApiError) &&
            !(error instanceof NetworkError) &&
            !isRequestCanceled(error)
          )
            console.error(error)
        }
        if (!isCurrentSession()) return
        auth.logout()
        return auth.generation
      })
      if (
        loggedOutGeneration === undefined ||
        loggedOutGeneration !== auth.generation ||
        revision !== getAuthSessionRevision()
      )
        return
      // main.ts도 세대가 바뀌면 캐시를 비우지만, 앱 설정과 상관없이 이전 회원 데이터가 남지 않게 여기서도 비운다
      await queries.cancelQueries()
      if (loggedOutGeneration !== auth.generation || revision !== getAuthSessionRevision()) return
      queries.clear()
      await router.push('/')
    },
    retry: false,
  })
}
