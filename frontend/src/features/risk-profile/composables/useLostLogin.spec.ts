import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { effectScope, nextTick, type EffectScope } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import { useLostLogin } from './useLostLogin'

// 다른 탭의 로그인 알림을 직접 보내고, 그 뒤 재발급은 끝난 로그인(401)으로 답한다
const otherTab = vi.hoisted(() => ({ notify: (_loggedOutSession?: string) => {} }))
vi.mock('@/features/auth/api/authSession', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  onAuthSessionChange: (listener: (loggedOutSession?: string) => void) => {
    otherTab.notify = listener
    return () => {}
  },
  getAuthSessionKey: () => 'session-key',
}))
vi.mock('@/features/auth/api/authApi', async () => {
  const { ApiError } = await import('@/shared/api')
  return {
    refreshAccessToken: () => Promise.reject(new ApiError(401, 'AUTH_REFRESH_INVALID', [])),
  }
})

let scope: EffectScope
beforeEach(() => {
  setActivePinia(createPinia())
  scope = effectScope()
})
afterEach(() => scope.stop())

function watchLostLogin() {
  const auth = useAuthStore()
  auth.setAccessToken('test-access')
  const lost = scope.run(() => useLostLogin())!
  return { auth, lost }
}

describe('로그인 지워짐 (#153)', () => {
  it('자동 인증 실패로 이 탭의 로그인이 지워지면 지워짐으로 본다', async () => {
    const { auth, lost } = watchLostLogin()

    auth.clearAfterAuthFailure()
    await nextTick()

    expect(lost.value).toBe(true)
  })

  it('이 탭에서 로그아웃하면 지워짐으로 보지 않는다', async () => {
    const { auth, lost } = watchLostLogin()

    auth.logout()
    await nextTick()

    expect(lost.value).toBe(false)
  })

  it('다른 탭의 로그아웃을 따라 비회원이 되면 지워짐으로 보지 않는다', async () => {
    const { auth, lost } = watchLostLogin()

    otherTab.notify('session-key')
    await vi.waitFor(() => expect(auth.isFollowingSession).toBe(false))

    expect(auth.isLoggedIn).toBe(false)
    expect(lost.value).toBe(false)
  })

  it('지워진 뒤 다시 로그인하면 지워짐이 풀린다', async () => {
    const { auth, lost } = watchLostLogin()
    auth.clearAfterAuthFailure()
    await nextTick()

    auth.setAccessToken('next-access')
    await nextTick()

    expect(lost.value).toBe(false)
  })

  it('지켜보기 전에 이미 비회원이면 지워짐으로 보지 않는다', () => {
    const lost = scope.run(() => useLostLogin())!

    expect(lost.value).toBe(false)
  })
})
