import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { watch } from 'vue'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'

import { useAuthStore } from '@/features/auth'
import { ApiError, createQueryClient, http } from '@/shared/api'
import KakaoSignupPage from './KakaoSignupPage.vue'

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

const SIGNUP = '/api/v1/auth/kakao/signup'
// 가입용 쿠키 확인과 닉네임 확인은 GET, 가입은 POST다
let pendingError: ApiError | null
let signupError: ApiError | null

function fakeServer() {
  vi.spyOn(http, 'get').mockImplementation(async (url) => {
    if (url !== SIGNUP) return { data: { available: true } }
    if (pendingError) throw pendingError
    return { data: { signupAttemptId: 'attempt-1' } }
  })
  vi.spyOn(http, 'post').mockImplementation(async () => {
    if (signupError) throw signupError
    return { data: { accessToken: 'access' } }
  })
}

async function mountPage() {
  const pinia = createPinia()
  setActivePinia(pinia)
  // main.ts처럼 인증 주체가 바뀌면 조회 캐시를 비운다
  const queryClient = createQueryClient()
  watch(
    () => useAuthStore().generation,
    () => queryClient.clear(),
    { flush: 'sync' },
  )
  const wrapper = mount(KakaoSignupPage, {
    global: {
      plugins: [pinia, [VueQueryPlugin, { queryClient }]],
      stubs: { AppLayout: { template: '<slot />' } },
    },
  })
  await flushPromises()
  return wrapper
}

type Page = Awaited<ReturnType<typeof mountPage>>

const button = (wrapper: Page, text: string) =>
  wrapper.findAll('button').find((candidate) => candidate.text() === text)!

async function typeNickname(wrapper: Page, nickname: string) {
  await wrapper.get('input[name="nickname"]').setValue(nickname)
  await vi.advanceTimersByTimeAsync(300)
  await flushPromises()
}

async function agree(wrapper: Page, count: number) {
  for (const box of wrapper.findAll('input[type="checkbox"]').slice(0, count)) {
    await box.setValue(true)
  }
}

beforeEach(() => {
  vi.stubGlobal('navigator', {
    locks: { request: (_name: string, fn: () => Promise<unknown>) => fn() },
  })
  vi.useFakeTimers()
  sessionStorage.clear()
  sessionStorage.setItem('etf-return-to', '/community')
  replace.mockClear()
  askTransfer.mockReset().mockResolvedValue()
  pendingError = null
  signupError = null
  vi.restoreAllMocks()
  fakeServer()
})
afterEach(() => vi.useRealTimers())

describe('카카오 가입 동의 화면', () => {
  it('닉네임을 쓸 수 있고 세 가지에 모두 동의해야 가입한다', async () => {
    const wrapper = await mountPage()
    expect(http.get).toHaveBeenCalledWith(SIGNUP, { params: { attemptId: 'attempt-1' } })
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 2)
    expect(button(wrapper, '가입하기').attributes('disabled')).toBeDefined()

    await agree(wrapper, 3)
    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(http.post).toHaveBeenCalledWith(
      SIGNUP,
      {
        signupAttemptId: 'attempt-1',
        nickname: '투자자1',
        agreedToTerms: true,
        agreedToPrivacy: true,
        agreedToAge14: true,
      },
      { onStaleAuthSuccess: expect.any(Function) },
    )
    expect(useAuthStore().accessToken).toBe('access')
    expect(replace).toHaveBeenCalledWith('/community')
  })

  it('돌아갈 곳이 없으면 가입 뒤 랜딩을 거치지 않고 ETF 목록(/etfs)으로 간다 (MVP-A03)', async () => {
    sessionStorage.clear()
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)
    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(replace).toHaveBeenCalledWith('/etfs')
  })

  it('가입한 뒤 비회원 테스트 결과 저장 선택을 마치고 나서 돌아간다 (MVP-T12 보충)', async () => {
    const finish = holdTransfer()
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)
    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(useAuthStore().accessToken).toBe('access')
    expect(askTransfer).toHaveBeenCalledOnce()
    expect(replace).not.toHaveBeenCalled()

    finish()
    await flushPromises()
    expect(replace).toHaveBeenCalledWith('/community')
  })

  it('저장 선택을 기다리는 동안 다른 화면으로 옮겨 갔으면 돌아가지 않는다', async () => {
    const finish = holdTransfer()
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)
    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    wrapper.unmount()
    finish()
    await flushPromises()
    expect(replace).not.toHaveBeenCalled()
  })

  it('돌아갈 곳이 없으면 닫기는 랜딩으로 간다', async () => {
    sessionStorage.clear()
    const wrapper = await mountPage()

    await button(wrapper, '닫기').trigger('click')

    expect(replace).toHaveBeenCalledWith('/')
  })

  it('닫으면 가입하지 않고 원래 화면으로 간다', async () => {
    const wrapper = await mountPage()

    await button(wrapper, '닫기').trigger('click')

    expect(http.post).not.toHaveBeenCalled()
    expect(replace).toHaveBeenCalledWith('/community')
  })

  it('보관한 회원번호가 없거나 만료됐으면 로그인 화면으로 보낸다', async () => {
    pendingError = new ApiError(410, 'AUTH_KAKAO_SIGNUP_EXPIRED', [])

    const wrapper = await mountPage()

    expect(replace).toHaveBeenCalledWith('/login')
    expect(wrapper.find('input[name="nickname"]').exists()).toBe(false)
    expect(sessionStorage.getItem('etf-return-to')).toBe('/community')
  })

  it('가입하는 순간 만료됐어도 로그인 화면으로 보낸다', async () => {
    signupError = new ApiError(410, 'AUTH_KAKAO_SIGNUP_EXPIRED', [])
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)

    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(replace).toHaveBeenCalledWith('/login')
  })

  it('응답을 기다리는 동안 닉네임을 바꾸면 앞 닉네임의 중복 오류를 붙이지 않는다', async () => {
    let reject!: (error: ApiError) => void
    vi.spyOn(http, 'post').mockImplementation(() => new Promise((_, fail) => (reject = fail)))
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)
    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    await typeNickname(wrapper, '투자자2')
    reject(new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', []))
    await flushPromises()

    expect(wrapper.text()).not.toContain('이미 쓰는 닉네임이에요.')
    expect(button(wrapper, '가입하기').attributes('disabled')).toBeUndefined()
  })

  it('닉네임이 그사이 겹치면 입력 아래에 안내하고 화면에 남는다', async () => {
    signupError = new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', [])
    const wrapper = await mountPage()
    await typeNickname(wrapper, '투자자1')
    await agree(wrapper, 3)

    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('이미 쓰는 닉네임이에요.')
    expect(replace).not.toHaveBeenCalled()
  })
})
