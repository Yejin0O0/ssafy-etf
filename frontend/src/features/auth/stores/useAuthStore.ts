import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

// 로그인 상태 (FE 컨벤션 6절 "인증 토큰과 재발급"). Access 토큰은 메모리에만 둔다.
// 요청 헤더 첨부·재발급·로그아웃(configureAuth)은 로그인 화면 작업에서 더한다
export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const isLoggedIn = computed(() => accessToken.value !== null)

  /** 로그인·가입에 성공해 받은 Access 토큰을 둔다. Refresh는 서버가 쿠키로 준다 */
  function setAccessToken(token: string) {
    accessToken.value = token
  }

  return { accessToken, isLoggedIn, setAccessToken }
})
