import { useMutation, useQuery } from '@tanstack/vue-query'

import { useAuthStore } from '../stores/useAuthStore'
import {
  checkKakaoSignup,
  loginWithKakao,
  signupWithKakao,
  type KakaoSignupRequest,
} from './authApi'
import { authKeys } from './authKeys'

/** 동의 화면에 들어올 때 가입용 쿠키가 유효한지 본다. 쿠키는 HttpOnly라 서버에 묻는다 */
export function usePendingKakaoSignup(attemptId: string) {
  return useQuery({
    queryKey: authKeys.pendingKakaoSignup(attemptId),
    queryFn: async () => (await checkKakaoSignup(attemptId)).signupAttemptId,
    // 화면을 연 때의 시도 번호를 지킨다. 다시 읽으면 다른 카카오 인증에 동의를 적용할 수 있다
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
  })
}

/** 카카오 로그인 뒤 /auth/callback에서 로그인을 마친다 */
export function useKakaoLogin() {
  const authStore = useAuthStore()
  return useMutation({
    mutationFn: loginWithKakao,
    onSuccess: (data) => authStore.setAccessToken(data.accessToken!),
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
