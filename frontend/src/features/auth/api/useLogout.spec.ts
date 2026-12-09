import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError, http } from '@/shared/api'
import { useAuthStore } from '../stores/useAuthStore'
import { withAuthSessionLock } from './authSession'
import { useLogout } from './useLogout'

const push = vi.fn<(to: string) => Promise<void>>()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))

let wrapper: VueWrapper
let queries: QueryClient
let logout: ReturnType<typeof useLogout>
beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient()
  queries.setQueryData(['my-info', 1], { nickname: '테스트회원' })
  push.mockReset()
  wrapper = mount(
    defineComponent({
      setup() {
        logout = useLogout()
        return () => null
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] } },
  )
})
afterEach(() => {
  wrapper.unmount()
  queries.clear()
  vi.restoreAllMocks()
})

describe('useLogout', () => {
  it('로그아웃 API를 재발급 없이 부르고, 회원 상태를 지운 뒤 메인 화면으로 간다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
    const auth = useAuthStore()
    const generation = auth.generation

    await logout.mutateAsync()
    await flushPromises()

    expect(post).toHaveBeenCalledWith('/api/v1/auth/logout', undefined, { skipAuthRefresh: true })
    expect(auth.accessToken).toBeNull()
    expect(auth.generation).not.toBe(generation)
    expect(queries.getQueryData(['my-info', 1])).toBeUndefined()
    expect(push).toHaveBeenCalledWith('/')
  })

  it('서버 로그아웃이 실패해도 브라우저는 비회원 상태가 되고 메인 화면으로 간다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(0, 'NETWORK_ERROR', []))
    const auth = useAuthStore()

    await logout.mutateAsync()
    await flushPromises()

    expect(auth.isLoggedIn).toBe(false)
    expect(queries.getQueryData(['my-info', 1])).toBeUndefined()
    expect(push).toHaveBeenCalledWith('/')
  })

  it('로그아웃이 세션 잠금을 기다리는 사이 다른 로그인으로 바뀌면 그 로그인을 끝내거나 지우지 않는다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
    const auth = useAuthStore()
    let releaseLock!: () => void
    const otherTabLogin = withAuthSessionLock(
      () =>
        new Promise<void>((resolve) => {
          releaseLock = resolve
        }),
    )

    const pending = logout.mutateAsync()
    await flushPromises()
    auth.setAccessToken('new-account')
    await flushPromises()
    releaseLock()
    await otherTabLogin
    await pending

    expect(post).not.toHaveBeenCalled()
    expect(auth.accessToken).toBe('new-account')
  })

  it('두 번 로그아웃해도 오류가 없다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })

    await logout.mutateAsync()
    await expect(logout.mutateAsync()).resolves.toBeUndefined()
    expect(useAuthStore().isLoggedIn).toBe(false)
  })
})
