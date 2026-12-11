import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, useQuery, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError, http, syncQueriesWithAuth } from '@/shared/api'
import { useAuthStore } from '../stores/useAuthStore'
import {
  getAuthSessionRevision,
  isAuthSessionRestoreBlocked,
  markAuthSessionChanged,
  withAuthSessionLock,
} from './authSession'
import { useLogout } from './useLogout'
import { useLogin } from './useLogin'

const push = vi.fn<(to: string) => Promise<void>>()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))

let wrapper: VueWrapper
let queries: QueryClient
let logout: ReturnType<typeof useLogout>
let login: ReturnType<typeof useLogin>
// 앱(main.ts)처럼 인증 세대 감시를 켠다. 캐시 정리를 확인하는 테스트만 켠다
let stopSync: (() => void) | undefined
function syncWithAuth() {
  const auth = useAuthStore()
  stopSync = syncQueriesWithAuth(queries, {
    generation: () => auth.generation,
    isLoggedIn: () => auth.isLoggedIn,
  })
}
beforeEach(() => {
  vi.stubGlobal('BroadcastChannel', undefined)
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
    clear: () => storage.clear(),
  })
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient()
  queries.setQueryData(['my-info', 1], { nickname: '테스트회원' })
  push.mockReset()
  wrapper = mount(
    defineComponent({
      setup() {
        logout = useLogout()
        login = useLogin()
        return () => null
      },
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] } },
  )
})
afterEach(() => {
  stopSync?.()
  stopSync = undefined
  useAuthStore().$dispose()
  wrapper.unmount()
  queries.clear()
  window.localStorage.clear()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('useLogout', () => {
  it('로그아웃 API를 재발급 없이 부르고, 회원 상태를 지운 뒤 메인 화면으로 간다', async () => {
    syncWithAuth()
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
    syncWithAuth()
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(0, 'NETWORK_ERROR', []))
    const auth = useAuthStore()

    await logout.mutateAsync()
    await flushPromises()

    expect(auth.isLoggedIn).toBe(false)
    expect(queries.getQueryData(['my-info', 1])).toBeUndefined()
    expect(push).toHaveBeenCalledWith('/')
  })

  it('실패한 로그아웃 뒤 새 저장소의 복원도 같은 쿠키를 재발급하지 않는다', async () => {
    const post = vi.spyOn(http, 'post').mockRejectedValue(new ApiError(0, 'NETWORK_ERROR', []))
    await logout.mutateAsync()
    post.mockClear()
    post.mockResolvedValue({ data: { accessToken: 'still-valid-cookie' } })
    setActivePinia(createPinia())
    const reloaded = useAuthStore()
    await reloaded.restore()
    expect(reloaded.isLoggedIn).toBe(false)
    expect(post).not.toHaveBeenCalled()
    // 명시적으로 다시 로그인하면 새 표식의 쿠키를 복원할 수 있다.
    markAuthSessionChanged()
    await reloaded.restore()
    expect(reloaded.isLoggedIn).toBe(true)
  })

  it('같은 로그인 알림이 요청 중 늦게 와도 로그아웃 의도를 유지한다', async () => {
    let receive!: (event: MessageEvent<unknown>) => void
    class Channel {
      set onmessage(handler: (event: MessageEvent<unknown>) => void) {
        receive = handler
      }
      postMessage() {}
      close() {}
    }
    useAuthStore().$dispose()
    vi.stubGlobal('BroadcastChannel', Channel)
    setActivePinia(createPinia())
    const auth = useAuthStore()
    auth.setAccessToken('access')
    let rejectLogout!: (error: unknown) => void
    const post = vi.spyOn(http, 'post').mockImplementationOnce(
      () =>
        new Promise((_, reject) => {
          rejectLogout = reject
        }),
    )
    // 컴포저블도 새 Pinia의 저장소를 받는다.
    wrapper.unmount()
    wrapper = mount(
      defineComponent({
        setup() {
          logout = useLogout()
          return () => null
        },
      }),
      { global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] } },
    )
    const pending = logout.mutateAsync()
    await flushPromises()
    receive(new MessageEvent('message', { data: 'changed' }))
    rejectLogout(new ApiError(0, 'NETWORK_ERROR', []))
    await pending
    await flushPromises()
    expect(auth.isLoggedIn).toBe(false)
    expect(isAuthSessionRestoreBlocked()).toBe(true)
    expect(post).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith('/')
  })

  it('자동 인증 실패는 복원을 차단하지 않고 네트워크 복구 뒤 같은 쿠키로 복원한다', async () => {
    const auth = useAuthStore()
    auth.clearAfterAuthFailure()
    expect(auth.isLoggedIn).toBe(false)
    expect(isAuthSessionRestoreBlocked()).toBe(false)
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'restored' } })
    setActivePinia(createPinia())
    const reloaded = useAuthStore()
    await reloaded.restore()
    expect(post).toHaveBeenCalledTimes(1)
    expect(reloaded.isLoggedIn).toBe(true)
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
    expect(queries.getQueryData(['my-info', 1])).toEqual({ nickname: '테스트회원' })
    expect(push).not.toHaveBeenCalled()
  })

  it('로그인 잠금 해제 뒤 onSuccess가 실행돼도 대기하던 로그아웃은 새 쿠키를 보내지 않는다', async () => {
    let finishLogin!: (value: { data: { accessToken: string } }) => void
    const post = vi.spyOn(http, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          finishLogin = resolve
        }),
    )
    const loggingIn = login.mutateAsync({ email: 'test@example.com', password: 'password1!' })
    await flushPromises()
    const pending = logout.mutateAsync()
    await flushPromises()
    finishLogin({ data: { accessToken: 'new-account' } })
    await loggingIn
    await pending
    expect(post).toHaveBeenCalledTimes(1)
    expect(useAuthStore().accessToken).toBe('new-account')
    expect(queries.getQueryData(['my-info', 1])).toEqual({ nickname: '테스트회원' })
    expect(push).not.toHaveBeenCalled()
  })

  it('기존 공유 표식은 읽히고 쓰기만 실패해도 대기하던 로그아웃이 새 로그인을 지킨다', async () => {
    window.localStorage.setItem('etf-auth-session-revision', 'old-login')
    useAuthStore().setAccessToken('old-account')
    vi.spyOn(window.localStorage, 'setItem').mockImplementation(() => {
      throw new DOMException('full', 'QuotaExceededError')
    })
    let finishLogin!: (value: { data: { accessToken: string } }) => void
    const post = vi
      .spyOn(http, 'post')
      .mockResolvedValue({ status: 204 })
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            finishLogin = resolve
          }),
      )
    const loggingIn = login.mutateAsync({ email: 'test@example.com', password: 'password1!' })
    await flushPromises()
    const pending = logout.mutateAsync()
    await flushPromises()
    finishLogin({ data: { accessToken: 'new-account' } })
    await loggingIn
    await pending
    expect(post).toHaveBeenCalledTimes(1)
    expect(useAuthStore().accessToken).toBe('new-account')
    expect(push).not.toHaveBeenCalled()
  })

  it('다른 탭의 새 쿠키로 재발급한 뒤에는 새 표식으로 로그아웃한다', async () => {
    const auth = useAuthStore()
    window.localStorage.setItem('etf-auth-session-revision', 'new-login')
    vi.spyOn(http, 'post').mockResolvedValue({
      data: { accessToken: 'refreshed-access' },
      status: 204,
    })
    const generation = auth.generation
    await auth.refresh()
    expect(auth.sessionRevision).toBe(getAuthSessionRevision())
    expect(auth.generation).toBe(generation + 1)
    await logout.mutateAsync()
    expect(auth.accessToken).toBeNull()
    expect(push).toHaveBeenCalledWith('/')
  })

  it('같은 로그인의 재발급은 실제 API를 거쳐도 인증 세대를 유지한다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'refreshed-access' } })
    const auth = useAuthStore()
    const generation = auth.generation
    const revision = auth.sessionRevision
    await auth.refresh()
    expect(auth.accessToken).toBe('refreshed-access')
    expect(auth.sessionRevision).toBe(revision)
    expect(auth.generation).toBe(generation)
  })

  it('재발급 잠금을 넘긴 직후 새 로그인 표식이 생기면 이전 응답에 새 표식을 붙이지 않는다', async () => {
    let finish!: (value: { data: { accessToken: string } }) => void
    vi.spyOn(http, 'post').mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const auth = useAuthStore()
    const originalRevision = auth.sessionRevision
    const refreshed = auth.refresh().catch((error: unknown) => error)
    await flushPromises()
    const successor = withAuthSessionLock(async () => {
      markAuthSessionChanged()
    })
    finish({ data: { accessToken: 'old-family-access' } })
    await successor
    expect(await refreshed).toMatchObject({ code: 'ERR_CANCELED' })
    expect(auth.accessToken).toBe('access')
    expect(auth.sessionRevision).toBe(originalRevision)
  })

  it('다른 탭의 변경 알림보다 잠금을 먼저 얻어도 공유 표식으로 새 로그인을 보호한다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
    let release!: () => void
    const otherLogin = withAuthSessionLock(
      () =>
        new Promise<void>((resolve) => {
          release = resolve
        }),
    )
    const pending = logout.mutateAsync()
    await flushPromises()
    window.localStorage.setItem('etf-auth-session-revision', 'another-tab-login')
    release()
    await otherLogin
    await pending
    expect(post).not.toHaveBeenCalled()
    expect(queries.getQueryData(['my-info', 1])).toBeDefined()
    expect(push).not.toHaveBeenCalled()
  })

  it('다른 탭의 알림이 늦어 로그아웃 시작 전에 쿠키가 교체돼도 새 로그인은 종료하지 않는다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
    window.localStorage.setItem('etf-auth-session-revision', 'new-login-before-logout')
    await logout.mutateAsync()
    expect(post).not.toHaveBeenCalled()
    expect(push).not.toHaveBeenCalled()
  })

  it('같은 화면에 남아 있는 공개 조회는 로그아웃 뒤 다시 불러와 표시한다', async () => {
    syncWithAuth()
    vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
    const responses: ((value: string) => void)[] = []
    const home = mount(
      defineComponent({
        setup() {
          const { data } = useQuery({
            queryKey: ['etf', 'home-index'],
            queryFn: () => new Promise<string>((resolve) => responses.push(resolve)),
          })
          return () => h('p', data.value ?? '불러오는 중')
        },
      }),
      { global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] } },
    )
    await flushPromises()
    responses[0]!('테스트ETF 지수 1')
    await flushPromises()
    expect(home.text()).toBe('테스트ETF 지수 1')

    // 홈에서 로그아웃하면 같은 주소로 이동해 화면이 그대로 남는다. 다시 부른 조회는 로그아웃이 끝난 뒤 응답한다
    await logout.mutateAsync()
    await flushPromises()
    responses.at(-1)!('테스트ETF 지수 2')
    await flushPromises()

    expect(home.text()).toBe('테스트ETF 지수 2')
    home.unmount()
  })

  it('두 번 로그아웃해도 오류가 없다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })

    await logout.mutateAsync()
    await expect(logout.mutateAsync()).resolves.toBeUndefined()
    expect(useAuthStore().isLoggedIn).toBe(false)
  })
})
