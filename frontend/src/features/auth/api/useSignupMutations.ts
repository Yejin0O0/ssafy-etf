import { useMutation } from '@tanstack/vue-query'

import { useAuthStore } from '../stores/useAuthStore'
import {
  confirmEmailVerification,
  sendEmailVerification,
  signup,
  type SignupRequest,
} from './authApi'

export function useSendEmailVerification() {
  return useMutation({ mutationFn: (email: string) => sendEmailVerification(email) })
}

export function useConfirmEmailVerification() {
  return useMutation({
    mutationFn: ({ email, code }: { email: string; code: string }) =>
      confirmEmailVerification(email, code),
  })
}

/** 가입하면 바로 로그인 상태가 된다. 받은 Access 토큰을 메모리에 둔다 */
export function useSignup() {
  const authStore = useAuthStore()
  return useMutation({
    mutationFn: (request: SignupRequest) => signup(request),
    onSuccess: (data) => authStore.setAccessToken(data.accessToken!),
  })
}
