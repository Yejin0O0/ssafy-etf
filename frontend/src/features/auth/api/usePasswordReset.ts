import { useMutation } from '@tanstack/vue-query'

import { useAuthStore } from '../stores/useAuthStore'
import { getAuthSessionRevision } from './authSession'
import { type PasswordResetRequest, requestPasswordReset, resetPassword } from './authApi'

/** 비밀번호 재설정 메일 요청 (MVP-A04) */
export function useRequestPasswordReset() {
  return useMutation({ mutationFn: (email: string) => requestPasswordReset(email) })
}

/**
 * 비밀번호 재설정 (MVP-A04). 서버가 그 계정의 모든 로그인 묶음을 끝내므로, 이 브라우저에 남은 로그인도 정리해
 * 로그인 화면으로 이동한다. 요청 뒤 시작된 새 로그인은 보존하고, 이전 세대의 진행 중인 복원은 무효화한다
 */
export function useResetPassword() {
  const auth = useAuthStore()
  return useMutation({
    mutationFn: async ({ token, newPassword }: PasswordResetRequest) => {
      const version = auth.localSessionVersion
      const revision = getAuthSessionRevision()
      await resetPassword(token, newPassword)
      return { version, revision }
    },
    onSuccess: async ({ version, revision }) => {
      if (auth.localSessionVersion !== version || getAuthSessionRevision() !== revision) {
        await auth.revalidateAfterPasswordReset()
        return
      }
      auth.logout()
    },
  })
}
