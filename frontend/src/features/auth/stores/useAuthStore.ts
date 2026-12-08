import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

import { ApiError } from '@/shared/api'
import { refreshAccessToken } from '../api/authApi'

// 로그인 상태 (FE 컨벤션 6절 "인증 토큰과 재발급"). Access 토큰은 메모리에만 둔다.
export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const isLoggedIn = computed(() => accessToken.value !== null)

  /** 로그인·가입에 성공해 받은 Access 토큰을 둔다. Refresh는 서버가 쿠키로 준다 */
  function setAccessToken(token: string) {
    accessToken.value = token
  }

  async function refresh(): Promise<string> {
    let data
    try {
      data = await refreshAccessToken()
    } catch (error) {
      if (!(error instanceof ApiError) || error.code !== 'AUTH_REFRESH_RETRY') throw error
      data = await refreshAccessToken()
    }
    if (!data.accessToken) throw new ApiError(502, 'UNKNOWN', [])
    setAccessToken(data.accessToken)
    return data.accessToken
  }

  // 서버 로그아웃 API 호출과 개인화 캐시 정리는 후속 작업에서 다룬다
  function logout() {
    accessToken.value = null
  }

  return { accessToken, isLoggedIn, setAccessToken, refresh, logout }
})
