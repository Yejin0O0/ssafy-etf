import { defineStore } from 'pinia'
import { computed, onScopeDispose, ref } from 'vue'

import { ApiError, createAuthCanceledError } from '@/shared/api'
import { refreshAccessToken } from '../api/authApi'
import {
  announceAuthSessionChange,
  announceAuthSessionLogout,
  getAuthSessionKey,
  getAuthSessionRevision,
  onAuthSessionChange,
} from '../api/authSession'

// 로그인 상태 (FE 컨벤션 6절 "인증 토큰과 재발급"). Access 토큰은 메모리에만 둔다.
export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const generation = ref(0)
  const sessionRevision = ref(getAuthSessionRevision())
  const isLoggedIn = computed(() => accessToken.value !== null)

  onScopeDispose(
    onAuthSessionChange((loggedOutSession) => {
      if (
        loggedOutSession !== undefined &&
        loggedOutSession !== getAuthSessionKey(sessionRevision.value)
      )
        return
      generation.value++
      accessToken.value = null
    }),
  )

  /** 로그인·가입에 성공해 받은 Access 토큰을 둔다. Refresh는 서버가 쿠키로 준다 */
  function setAccessToken(token: string) {
    generation.value++
    accessToken.value = token
    sessionRevision.value = getAuthSessionRevision()
    announceAuthSessionChange()
  }

  async function refresh(): Promise<string> {
    const startedGeneration = generation.value
    function assertCurrentGeneration() {
      if (generation.value !== startedGeneration) throw createAuthCanceledError()
    }
    let responseRevision = sessionRevision.value
    const requestRefresh = () =>
      refreshAccessToken((revision) => {
        responseRevision = revision
      })
    let data
    try {
      data = await requestRefresh()
    } catch (error) {
      assertCurrentGeneration()
      if (!(error instanceof ApiError) || error.code !== 'AUTH_REFRESH_RETRY') throw error
      data = await requestRefresh().catch((cause: unknown) => {
        assertCurrentGeneration()
        throw cause
      })
    }
    assertCurrentGeneration()
    if (!data.accessToken) throw new ApiError(502, 'UNKNOWN', [])
    if (responseRevision !== getAuthSessionRevision()) throw createAuthCanceledError()
    // 다른 로그인에서 얻은 Access로 바뀌면 이전 회원의 조회도 무효화한다. 같은 로그인 재발급은 세대를 유지한다.
    if (sessionRevision.value !== responseRevision) generation.value++
    sessionRevision.value = responseRevision
    accessToken.value = data.accessToken
    return data.accessToken
  }

  // 메모리의 로그인 상태만 버린다. 서버 로그아웃과 캐시 정리·화면 이동은 useLogout이 한다
  function logout() {
    generation.value++
    accessToken.value = null
    announceAuthSessionLogout(sessionRevision.value)
  }

  return { accessToken, generation, sessionRevision, isLoggedIn, setAccessToken, refresh, logout }
})
