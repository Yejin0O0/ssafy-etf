import { defineStore } from 'pinia'
import { computed, onScopeDispose, ref } from 'vue'

import { ApiError, createAuthCanceledError, isRequestCanceled, NetworkError } from '@/shared/api'
import { refreshAccessToken } from '../api/authApi'
import {
  blockAuthSessionRestore,
  announceAuthSessionChange,
  announceAuthSessionLogout,
  getAuthSessionKey,
  getAuthSessionRevision,
  onAuthSessionChange,
} from '../api/authSession'

/** Access 토큰의 회원 ID(sub). 서명 확인 없이 같은 계정인지 비교하는 데만 쓴다 */
function memberIdOf(token: string | null): string | null {
  const payload = token?.split('.')[1]
  if (!payload) return null
  try {
    const claims: unknown = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/')))
    if (claims && typeof claims === 'object' && 'sub' in claims && typeof claims.sub === 'string')
      return claims.sub
  } catch {
    // 회원 ID를 읽지 못하면 계정 전환으로 보지 않는다
  }
  return null
}

/** 예상하지 못한 오류만 남긴다. 401·네트워크 오류·취소는 비로그인으로 두는 예상된 결과다 (FE 컨벤션 8절) */
function logUnexpected(error: unknown) {
  if (!(error instanceof ApiError) && !(error instanceof NetworkError) && !isRequestCanceled(error))
    console.error(error)
}

// 로그인 상태 (FE 컨벤션 6절 "인증 토큰과 재발급"). Access 토큰은 메모리에만 둔다.
export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null)
  const generation = ref(0)
  // 이 탭의 명시적 로그인·로그아웃만 바꾼다. 같은 로그인 알림은 로그아웃 의도를 취소하지 않는다.
  const localSessionVersion = ref(0)
  const sessionRevision = ref(getAuthSessionRevision())
  const isLoggedIn = computed(() => accessToken.value !== null)
  /** 로그인한 회원 ID(토큰의 sub). 같은 계정인지 가르는 데만 쓴다 */
  const memberId = computed(() => memberIdOf(accessToken.value))
  // 시작 복원과 그 사이 온 알림의 재발급. 화면 가드가 이것을 기다린다
  let restoring: Promise<void> = Promise.resolve()
  let restored = true
  const followingSession = ref<Promise<void> | null>(null)
  const isFollowingSession = computed(() => followingSession.value !== null)
  function trackRestoring(promise: Promise<void>) {
    restoring = promise
    restored = false
    void promise.then(() => {
      if (restoring === promise) restored = true
    })
  }
  const accountSwitchListeners = new Set<() => void>()
  // 다른 탭의 알림을 받기 전 회원. 알림이 이어져도 처음 회원과 비교한다. undefined는 따라가는 중이 아님
  let memberBeforeChange: string | null | undefined

  onScopeDispose(
    onAuthSessionChange((loggedOutSession) => {
      if (
        loggedOutSession !== undefined &&
        loggedOutSession !== getAuthSessionKey(sessionRevision.value)
      )
        return
      if (loggedOutSession !== undefined) {
        blockAuthSessionRestore(sessionRevision.value)
      }
      if (memberBeforeChange === undefined) memberBeforeChange = memberIdOf(accessToken.value)
      // 알림 전에 시작한 요청 결과는 세대가 바뀌어 버려진다
      generation.value++
      accessToken.value = null
      const following = followSharedSession()
      followingSession.value = following
      void following.then(() => {
        if (followingSession.value === following) followingSession.value = null
      })
      // 시작 복원 중에 온 알림이면 화면 가드가 이 재발급까지 기다린다
      if (!restored) trackRestoring(following)
    }),
  )

  /** 공유 Refresh 쿠키로 다른 탭이 바꾼 로그인을 따른다. 끝난 로그인이면 비로그인으로 둔다 */
  async function followSharedSession() {
    try {
      await refresh()
    } catch (error) {
      logUnexpected(error)
      // 더 새 알림이나 이 탭의 로그인·로그아웃이 이어받았으면 그쪽이 정리한다
      if (isRequestCanceled(error)) return
      // 로그인이 끝났거나(401) 네트워크 오류다. 다른 탭에 로그아웃을 알리지 않고 이 탭만 비로그인으로 둔다
      // 실패 뒤에도 마지막 회원은 기억해 후속 성공 시 계정 전환을 판단한다.
      return
    }
  }

  /** 앱 시작 시 공유 Refresh 쿠키로 로그인을 복원한다. 실패하면 조용히 비로그인으로 시작한다 */
  function restore(): Promise<void> {
    trackRestoring(
      refresh().then(
        () => undefined,
        (error: unknown) => logUnexpected(error),
      ),
    )
    return restoring
  }

  /** 화면 가드가 로그인 여부를 판단하기 전에 시작 복원을 기다린다 */
  async function whenRestored(): Promise<void> {
    let current: Promise<void>
    do {
      current = restoring
      await current
    } while (current !== restoring)
  }

  /** 다른 탭의 로그인으로 다른 계정이 되면 알린다. 화면 이동은 받는 쪽이 한다 */
  function onAccountSwitch(listener: () => void): () => void {
    accountSwitchListeners.add(listener)
    return () => accountSwitchListeners.delete(listener)
  }

  /** 로그인·가입에 성공해 받은 Access 토큰을 둔다. Refresh는 서버가 쿠키로 준다 */
  function setAccessToken(token: string) {
    followingSession.value = null
    localSessionVersion.value++
    memberBeforeChange = undefined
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
    const previous =
      memberBeforeChange === undefined ? memberIdOf(accessToken.value) : memberBeforeChange
    const current = memberIdOf(data.accessToken)
    const switched = previous !== null && current !== null && previous !== current
    // 다른 로그인이나 다른 회원의 Access로 바뀌면 이전 회원의 요청 결과·조회를 무효화한다.
    // 세션 표식이 아직 그대로여도 회원이 다르면 이전 계정의 요청을 새 토큰으로 다시 보내지 않는다 (#58).
    // 같은 로그인의 같은 회원 재발급은 세대를 유지한다.
    if (sessionRevision.value !== responseRevision || switched) generation.value++
    sessionRevision.value = responseRevision
    memberBeforeChange = undefined
    accessToken.value = data.accessToken
    if (switched) for (const notify of accountSwitchListeners) notify()
    return data.accessToken
  }

  /** 재설정 요청 중 시작된 로그인이 서버 폐기 이후에도 유효한지 확인한다. */
  async function revalidateAfterPasswordReset() {
    const version = localSessionVersion.value
    const revision = getAuthSessionRevision()
    try {
      await refresh()
    } catch (error) {
      logUnexpected(error)
      if (localSessionVersion.value !== version || getAuthSessionRevision() !== revision) return
      // 서버가 거절한 로그인만 이 탭에서 정리한다. 일시적인 통신 실패로 새 로그인을 끝내지 않는다.
      if (error instanceof ApiError && error.status === 401) clearAfterAuthFailure()
    }
  }

  // 자동 인증 실패는 이 탭의 메모리만 정리한다. 공유 쿠키의 복원은 막지 않는다.
  function clearAfterAuthFailure() {
    if (memberBeforeChange === undefined) memberBeforeChange = memberIdOf(accessToken.value)
    generation.value++
    accessToken.value = null
  }

  // 사용자의 명시적 로그아웃은 같은 로그인의 자동 복원을 지속 차단한다.
  function logout() {
    followingSession.value = null
    localSessionVersion.value++
    blockAuthSessionRestore(sessionRevision.value)
    memberBeforeChange = undefined
    generation.value++
    accessToken.value = null
    announceAuthSessionLogout(sessionRevision.value)
  }

  return {
    accessToken,
    generation,
    localSessionVersion,
    sessionRevision,
    isLoggedIn,
    memberId,
    isFollowingSession,
    setAccessToken,
    refresh,
    restore,
    whenRestored,
    onAccountSwitch,
    logout,
    clearAfterAuthFailure,
    revalidateAfterPasswordReset,
  }
})
