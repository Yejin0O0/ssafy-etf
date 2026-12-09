import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/useAuthStore'
import { logout as logoutSession } from './authApi'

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
      try {
        await logoutSession()
      } catch (error) {
        // 서버 묶음을 끝내지 못해도 화면은 비회원으로 돌린다. 원인은 남긴다
        console.error(error)
      }
      auth.logout()
      await queries.cancelQueries()
      queries.clear()
      await router.push('/')
    },
    retry: false,
  })
}
