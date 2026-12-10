import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'

import { createQueryClient, http } from '@/shared/api'
import KakaoSignupPage from './KakaoSignupPage.vue'
import LoginPage from './LoginPage.vue'

// 로그인 화면에서 카카오로 떠났다가 가입 동의 화면으로 돌아오는 흐름 (MVP-A03).
// 카카오에 다녀오면 앱이 새로 뜨므로 두 화면은 sessionStorage만 함께 쓴다
const { replace, route } = vi.hoisted(() => ({
  replace: vi.fn<(to: unknown) => void>(),
  route: { query: {} as Record<string, string> },
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }), useRoute: () => route }))

function leaveLoginForKakao(query: Record<string, string>) {
  route.query = query
  const login = mount(LoginPage, {
    global: {
      stubs: {
        AppLayout: { template: '<slot />' },
        LoginForm: {
          template: '<button data-test="kakao" @click="$emit(\'kakao-start\')">카카오</button>',
          emits: ['kakao-start'],
        },
      },
    },
  })
  return login
    .get('[data-test="kakao"]')
    .trigger('click')
    .then(() => login.unmount())
}

async function openConsent() {
  route.query = { attemptId: 'attempt-1' }
  const pinia = createPinia()
  setActivePinia(pinia)
  const wrapper = mount(KakaoSignupPage, {
    global: {
      plugins: [pinia, [VueQueryPlugin, { queryClient: createQueryClient() }]],
      stubs: { AppLayout: { template: '<slot />' } },
    },
  })
  await flushPromises()
  return wrapper
}

type Consent = Awaited<ReturnType<typeof openConsent>>
const button = (wrapper: Consent, text: string) =>
  wrapper.findAll('button').find((candidate) => candidate.text() === text)!

async function signUp(wrapper: Consent) {
  await wrapper.get('input[name="nickname"]').setValue('투자자1')
  await vi.advanceTimersByTimeAsync(300)
  await flushPromises()
  for (const box of wrapper.findAll('input[type="checkbox"]')) await box.setValue(true)
  await button(wrapper, '가입하기').trigger('click')
  await flushPromises()
}

beforeEach(() => {
  vi.stubGlobal('navigator', {
    locks: { request: (_name: string, fn: () => Promise<unknown>) => fn() },
  })
  vi.useFakeTimers()
  sessionStorage.clear()
  replace.mockClear()
  vi.restoreAllMocks()
  vi.spyOn(http, 'get').mockImplementation(async (url) =>
    url === '/api/v1/auth/kakao/signup'
      ? { data: { signupAttemptId: 'attempt-1' } }
      : { data: { available: true } },
  )
  vi.spyOn(http, 'post').mockResolvedValue({ data: { accessToken: 'access' } })
})
afterEach(() => vi.useRealTimers())

describe('카카오 신규 가입의 돌아갈 곳', () => {
  it('로그인 화면의 돌아갈 곳으로 가입 뒤 돌아간다', async () => {
    await leaveLoginForKakao({ returnTo: '/community?page=2' })
    await signUp(await openConsent())

    expect(replace).toHaveBeenLastCalledWith('/community?page=2')
  })

  it('동의 화면을 닫아도 로그인 화면의 돌아갈 곳으로 간다', async () => {
    await leaveLoginForKakao({ returnTo: '/community?page=2' })
    await button(await openConsent(), '닫기').trigger('click')

    expect(replace).toHaveBeenLastCalledWith('/community?page=2')
  })

  it('앞 시도의 돌아갈 곳을 다음 시도에 쓰지 않는다', async () => {
    await leaveLoginForKakao({ returnTo: '/community?page=2' })
    await signUp(await openConsent())

    await leaveLoginForKakao({})
    await signUp(await openConsent())

    expect(replace).toHaveBeenLastCalledWith('/etfs')
  })
})
