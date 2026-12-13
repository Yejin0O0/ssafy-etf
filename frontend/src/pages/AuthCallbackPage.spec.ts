import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'

import { useAuthStore } from '@/features/auth'
import { ApiError, createQueryClient, http } from '@/shared/api'
import AuthCallbackPage from './AuthCallbackPage.vue'

const { replace } = vi.hoisted(() => ({ replace: vi.fn<(to: string) => void>() }))
vi.mock('vue-router', () => ({
  useRouter: () => ({ replace }),
  useRoute: () => ({ query: { attemptId: 'attempt-1' } }),
}))

const { askTransfer } = vi.hoisted(() => ({ askTransfer: vi.fn<() => Promise<void>>() }))
vi.mock('@/features/risk-profile', () => ({ askGuestResultTransfer: askTransfer }))

/** 저장 선택이 끝나지 않은 채로 둔다. 돌려받은 함수를 부르면 끝난다 */
function holdTransfer() {
  let finish!: () => void
  askTransfer.mockReturnValueOnce(new Promise<void>((resolve) => (finish = resolve)))
  return () => finish()
}

function renderPage() {
  return mount(AuthCallbackPage, {
    global: {
      plugins: [[VueQueryPlugin, { queryClient: createQueryClient() }]],
      stubs: { AppLayout: { template: '<slot />' } },
    },
  })
}

async function mountPage() {
  renderPage()
  await flushPromises()
}

beforeEach(() => {
  vi.stubGlobal('navigator', {
    locks: { request: (_name: string, fn: () => Promise<unknown>) => fn() },
  })
  setActivePinia(createPinia())
  sessionStorage.clear()
  replace.mockClear()
  vi.restoreAllMocks()
  askTransfer.mockReset().mockResolvedValue()
})

describe('카카오 로그인 뒤 /auth/callback', () => {
  it('Access를 받아 로그인 상태가 되고 돌아갈 곳으로 간다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })

    await mountPage()

    expect(http.post).toHaveBeenCalledWith('/api/v1/auth/kakao/login', undefined, {
      params: { attemptId: 'attempt-1' },
      onStaleAuthSuccess: expect.any(Function),
    })
    expect(useAuthStore().accessToken).toBe('access')
    expect(replace).toHaveBeenCalledWith('/me')
    expect(sessionStorage.length).toBe(0)
  })

  it('로그인한 뒤 비회원 테스트 결과 저장 선택을 마치고 나서 돌아간다 (MVP-T12 보충)', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })
    const finish = holdTransfer()

    await mountPage()

    expect(useAuthStore().accessToken).toBe('access')
    expect(askTransfer).toHaveBeenCalledOnce()
    expect(replace).not.toHaveBeenCalled()

    finish()
    await flushPromises()
    expect(replace).toHaveBeenCalledWith('/me')
  })

  it('로그인에 실패하면 저장 여부를 묻지 않는다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(401, 'AUTH_OAUTH_FAILED', []))

    await mountPage()

    expect(askTransfer).not.toHaveBeenCalled()
  })

  it('돌아갈 곳이 없으면 랜딩을 거치지 않고 ETF 목록(/etfs)으로 간다 (MVP-A03)', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })

    await mountPage()

    expect(replace).toHaveBeenCalledWith('/etfs')
  })

  it('기다리는 동안 화면을 떠났으면 로그인만 마치고 이동하지 않는다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    let resolve!: (response: unknown) => void
    vi.spyOn(http, 'post').mockImplementation(() => new Promise((done) => (resolve = done)))
    const wrapper = renderPage()
    await flushPromises()

    wrapper.unmount()
    sessionStorage.setItem('etf-return-to', '/community')
    resolve({ data: { accessToken: 'access' } })
    await flushPromises()

    expect(useAuthStore().accessToken).toBe('access')
    expect(replace).not.toHaveBeenCalled()
    expect(sessionStorage.getItem('etf-return-to')).toBe('/community')
  })

  it('화면을 떠난 뒤 실패해도 새 로그인 시도의 복귀 주소를 보존한다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    let reject!: (error: unknown) => void
    vi.spyOn(http, 'post').mockImplementation(() => new Promise((_, fail) => (reject = fail)))
    const wrapper = renderPage()
    await flushPromises()

    wrapper.unmount()
    sessionStorage.setItem('etf-return-to', '/community')
    reject(new ApiError(401, 'AUTH_OAUTH_FAILED', []))
    await flushPromises()

    expect(replace).not.toHaveBeenCalled()
    expect(sessionStorage.getItem('etf-return-to')).toBe('/community')
  })

  it('Access를 받지 못하면 로그인 화면에 실패와 돌아갈 곳을 전달한다', async () => {
    sessionStorage.setItem('etf-return-to', '/me')
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(401, 'AUTH_OAUTH_FAILED', []))

    await mountPage()

    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(replace).toHaveBeenCalledWith('/login?error=AUTH_OAUTH_FAILED&returnTo=%2Fme')
    expect(sessionStorage.getItem('etf-return-to')).toBeNull()
  })
})
