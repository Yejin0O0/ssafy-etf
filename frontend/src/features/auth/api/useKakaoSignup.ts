import { useMutation, useQuery } from '@tanstack/vue-query'

import { useAuthStore } from '../stores/useAuthStore'
import { checkKakaoSignup, signupWithKakao, type KakaoSignupRequest } from './authApi'
import { authKeys } from './authKeys'

/** 동의 화면에 들어올 때 가입용 쿠키가 유효한지 본다. 쿠키는 HttpOnly라 서버에 묻는다 */
export function usePendingKakaoSignup() {
  return useQuery({
    queryKey: authKeys.pendingKakaoSignup(),
    queryFn: async () => {
      await checkKakaoSignup()
      return true
    },
    retry: false,
    gcTime: 0,
    refetchOnWindowFocus: false,
  })
}

/** 가입하면 바로 로그인 상태가 된다 */
export function useKakaoSignup() {
  const authStore = useAuthStore()
  return useMutation({
    mutationFn: (request: KakaoSignupRequest) => signupWithKakao(request),
    onSuccess: (data) => authStore.setAccessToken(data.accessToken!),
  })
}
