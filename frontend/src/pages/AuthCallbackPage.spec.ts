import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'

import { useAuthStore } from '@/features/auth'
import { ApiError, http } from '@/shared/api'
import AuthCallbackPage from './AuthCallbackPage.vue'

const { replace } = vi.hoisted(() => ({ replace: vi.fn<(to: string) => void>() }))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }) }))

function mountPage() {
  mount(AuthCallbackPage, { global: { stubs: { AppLayout: { template: '<slot />' } } } })
  return flushPromises()
}

beforeEach(() => {
  setActivePinia(createPinia())
  sessionStorage.clear()
  replace.mockClear()
  vi.restoreAllMocks()
})

describe('카카오 로그인 뒤 /auth/callback', () => {
  it('Access를 받아 로그인 상태가 되고 돌아갈 곳으로 간다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })

    await mountPage()

    expect(useAuthStore().accessToken).toBe('access')
    expect(replace).toHaveBeenCalledWith('/me')
    expect(sessionStorage.length).toBe(0)
  })

  it('돌아갈 곳이 없으면 메인으로 간다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })

    await mountPage()

    expect(replace).toHaveBeenCalledWith('/')
  })

  it('Access를 받지 못하면 로그인 화면에서 실패를 안내하고 돌아갈 곳은 남긴다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))

    await mountPage()

    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(replace).toHaveBeenCalledWith('/login?error=AUTH_OAUTH_FAILED')
    expect(sessionStorage.getItem('etf-return-to')).toBe('/me')
  })
})
