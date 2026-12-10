import { useMutation } from '@tanstack/vue-query'

import { useAuthStore } from '../stores/useAuthStore'
import { requestPasswordReset, resetPassword } from './authApi'

/** 비밀번호 재설정 메일 요청 (MVP-A04) */
export function useRequestPasswordReset() {
  return useMutation({ mutationFn: (email: string) => requestPasswordReset(email) })
}

/**
 * 비밀번호 재설정 (MVP-A04). 서버가 그 계정의 모든 로그인 묶음을 끝내므로, 이 브라우저에 남은 로그인도 정리해
 * 로그인 화면이 회원으로 보고 다른 곳으로 보내지 않게 한다. 로그인 복원이 진행 중이면 끝난 뒤 정리한다
 */
export function useResetPassword() {
  const auth = useAuthStore()
  return useMutation({
    mutationFn: ({ token, newPassword }: { token: string; newPassword: string }) =>
      resetPassword(token, newPassword),
    onSuccess: async () => {
      await auth.whenRestored()
      if (auth.isLoggedIn) auth.logout()
    },
  })
}
