import { describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import RiskProfileResultPage from '@/pages/RiskProfileResultPage.vue'
import router from '@/router'
import { ApiError, http } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import { onAuthSessionChange } from '../api/authSession'

vi.mock('../api/authApi')
vi.mock('../api/authSession')

describe('복원 중 라우터 가드', () => {
  it('대기 중 다른 탭 알림이 오면 후속 재발급까지 기다린다', async () => {
    setActivePinia(createPinia())
    vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () => new Promise((resolve) => finishes.push(resolve)),
    )
    const auth = useAuthStore()
    void auth.restore()
    let navigated = false
    const navigation = router.push('/login').then(() => {
      navigated = true
    })
    await new Promise((resolve) => setTimeout(resolve))
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    finishes[0]!({ accessToken: 'old' })
    await new Promise((resolve) => setTimeout(resolve))
    expect(navigated).toBe(false)
    finishes[1]!({ accessToken: 'new' })
    await navigation
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
  it.each(['/', '/etfs', '/community'])(
    '공개 화면 %s는 복원 응답을 기다리지 않는다',
    async (path) => {
      setActivePinia(createPinia())
      vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
      let finish!: (data: { accessToken: string }) => void
      vi.mocked(refreshAccessToken).mockImplementation(
        () =>
          new Promise((resolve) => {
            finish = resolve
          }),
      )
      const auth = useAuthStore()
      void auth.restore()
      const waiting = vi.spyOn(auth, 'whenRestored')
      const navigation = router.push(path)
      await new Promise((resolve) => setTimeout(resolve))
      const callsBeforeRestoration = waiting.mock.calls.length
      finish({ accessToken: 'restored' })
      await navigation
      expect(callsBeforeRestoration).toBe(0)
      expect(router.currentRoute.value.path).toBe(path)
      waiting.mockRestore()
    },
  )
  it.each(['/me', '/members/1', '/community?tab=following'])(
    '로그인 여부를 판단하는 %s는 복원까지 기다린다',
    async (path) => {
      setActivePinia(createPinia())
      vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
      let finish!: (data: { accessToken: string }) => void
      vi.mocked(refreshAccessToken).mockImplementation(
        () =>
          new Promise((resolve) => {
            finish = resolve
          }),
      )
      const auth = useAuthStore()
      void auth.restore()
      let navigated = false
      const navigation = router.push(path).then(() => {
        navigated = true
      })
      await new Promise((resolve) => setTimeout(resolve))
      expect(navigated).toBe(false)
      finish({ accessToken: 'restored' })
      await navigation
      expect(router.currentRoute.value.fullPath).toBe(path)
    },
  )
  it.each(['/test/result', '/test/result?view=account'])(
    '회원·비회원 결과를 고르는 %s는 복원을 기다린다 (MVP-T06)',
    async (path) => {
      setActivePinia(createPinia())
      vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
      vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: 'restored' })
      const auth = useAuthStore()
      void auth.restore()
      const waiting = vi.spyOn(auth, 'whenRestored')
      await router.push(path)
      expect(waiting).toHaveBeenCalled()
      waiting.mockRestore()
    },
  )
  it('새로고침 뒤 복원이 비회원으로 끝나면 /me는 로그인 화면으로 가고 돌아갈 곳을 /me로 둔다', async () => {
    setActivePinia(createPinia())
    vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
    let fail!: (error: unknown) => void
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((_, reject) => {
          fail = reject
        }),
    )
    const auth = useAuthStore()
    void auth.restore()
    const navigation = router.push('/me')
    await new Promise((resolve) => setTimeout(resolve))
    fail(new ApiError(401, 'UNAUTHORIZED', []))
    await navigation
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/me')
  })
})

describe('결과 화면을 보는 중 다른 탭의 인증 복원', () => {
  it.each([true, false])('인증 복원 결과에 따라 이동한다 (%s)', async (success) => {
    setActivePinia(createPinia())
    vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
    useAuthStore().setAccessToken('test-access')
    let finishRefresh!: () => void
    vi.mocked(refreshAccessToken).mockImplementationOnce(
      () =>
        new Promise((resolve, reject) => {
          finishRefresh = () => {
            if (success) resolve({ accessToken: 'renewed-access' })
            else reject(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
          }
        }),
    )
    const get = vi.spyOn(http, 'get').mockImplementation(() => new Promise(() => {}))
    const resultRouter = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/test', component: { render: () => null } },
        { path: '/test/result', component: RiskProfileResultPage },
      ],
    })
    const queryClient = new QueryClient()
    await resultRouter.push('/test/result')
    const wrapper = mount(RouterView, {
      global: { plugins: [resultRouter, [VueQueryPlugin, { queryClient }]] },
    })

    try {
      await flushPromises()
      expect(get).toHaveBeenCalledTimes(1)
      vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
      await flushPromises()
      expect(resultRouter.currentRoute.value.path).toBe('/test/result')
      expect(wrapper.find('[data-testid="result-loading"]').exists()).toBe(true)

      finishRefresh()
      await flushPromises()
      expect(resultRouter.currentRoute.value.path).toBe(success ? '/test/result' : '/test')
      expect(get).toHaveBeenCalledTimes(success ? 2 : 1)
    } finally {
      wrapper.unmount()
      queryClient.clear()
      get.mockRestore()
    }
  })
})
