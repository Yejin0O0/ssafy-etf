import { useMutation } from '@tanstack/vue-query'

import { requestPasswordReset, resetPassword } from './authApi'

/** 비밀번호 재설정 메일 요청 (MVP-A04) */
export function useRequestPasswordReset() {
  return useMutation({ mutationFn: (email: string) => requestPasswordReset(email) })
}

/** 비밀번호 재설정 (MVP-A04) */
export function useResetPassword() {
  return useMutation({
    mutationFn: ({ token, newPassword }: { token: string; newPassword: string }) =>
      resetPassword(token, newPassword),
  })
}
