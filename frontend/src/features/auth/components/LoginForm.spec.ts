import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import LoginForm from './LoginForm.vue'
import { useAuthStore } from '../stores/useAuthStore'
import { login } from '../api/authApi'

vi.mock('../api/authApi')
let wrapper: VueWrapper

beforeEach(() => {
  setActivePinia(createPinia())
  vi.mocked(login).mockResolvedValue({ accessToken: 'access' })
})
afterEach(() => {
  wrapper?.unmount()
  vi.resetAllMocks()
  vi.unstubAllGlobals()
})

function mountForm(props: { returnTo?: string } = {}) {
  const router = createRouter({ history: createMemoryHistory(), routes: [] })
  wrapper = mount(LoginForm, {
    props,
    global: { plugins: [router, [VueQueryPlugin, { queryClient: new QueryClient() }]] },
  })
  return wrapper
}

async function submit() {
  await wrapper.find('input[name="email"]').setValue('user@example.com')
  await wrapper.find('input[name="password"]').setValue('password1!')
  await wrapper.find('form').trigger('submit')
  await flushPromises()
}

describe('LoginForm', () => {
  it('성공하면 Access 토큰을 저장하고 logged-in을 보낸다', async () => {
    mountForm()
    await submit()
    expect(login).toHaveBeenCalledWith({ email: 'user@example.com', password: 'password1!' })
    expect(useAuthStore().accessToken).toBe('access')
    expect(wrapper.emitted('logged-in')).toHaveLength(1)
  })
  it.each([
    [401, 'AUTH_LOGIN_FAILED', '이메일 또는 비밀번호가 맞지 않아요'],
    [429, 'AUTH_LOGIN_LOCKED', '로그인 시도가 많아요. 10분 뒤 다시 시도해 주세요'],
  ])('%s %s면 오류를 안내하고 입력값을 유지한다', async (status, code, message) => {
    vi.mocked(login).mockRejectedValue(new ApiError(status, code, []))
    mountForm()
    await submit()
    expect(wrapper.get('[role="alert"]').text()).toBe(message)
    expect(wrapper.get<HTMLInputElement>('input[name="email"]').element.value).toBe(
      'user@example.com',
    )
    expect(wrapper.get<HTMLInputElement>('input[name="password"]').element.value).toBe('password1!')
    expect(wrapper.emitted('logged-in')).toBeUndefined()
  })
  it('가입하기·비밀번호 찾기·카카오 로그인 링크는 정한 주소로 간다', () => {
    mountForm()
    const links = wrapper.findAll('a')
    for (const [label, href] of [
      ['가입하기', '/signup'],
      ['비밀번호 찾기', '/password/forgot'],
      ['카카오로 로그인', '/api/v1/auth/oauth2/authorization/kakao'],
    ])
      expect(links.find((link) => link.text() === label)?.attributes('href')).toBe(href)
  })
  it('Web Locks 미지원이면 카카오 인증을 막고 브라우저 안내를 보여준다', async () => {
    vi.stubGlobal('navigator', {})
    mountForm()
    await wrapper.get('a[href="/api/v1/auth/oauth2/authorization/kakao"]').trigger('click')
    expect(wrapper.get('[role="alert"]').text()).toContain('최신 Chrome이나 Edge')
    expect(wrapper.emitted('kakao-start')).toBeUndefined()
  })
  it('로그인 요청 중에는 중복 제출하지 않는다', async () => {
    vi.mocked(login).mockReturnValue(new Promise(() => {}))
    mountForm()
    await submit()
    await wrapper.find('form').trigger('submit')
    expect(login).toHaveBeenCalledTimes(1)
    expect(wrapper.get('button[type="submit"]').attributes('disabled')).toBeDefined()
  })
  it('다른 인증으로 바뀌어 취소된 로그인은 성공이나 오류를 표시하지 않는다', async () => {
    vi.mocked(login).mockRejectedValue(createAuthCanceledError())
    mountForm()
    await submit()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.emitted('logged-in')).toBeUndefined()
  })

  it('돌아갈 곳이 있으면 가입하기 링크에 이어 붙이고, 허용하지 않는 값은 버린다 (MVP-A03)', () => {
    const link = () => wrapper.findAll('a').find((a) => a.text() === '가입하기')!
    mountForm({ returnTo: '/etfs/069500?tab=info' })
    expect(link().attributes('href')).toBe('/signup?returnTo=%2Fetfs%2F069500%3Ftab%3Dinfo')
    wrapper.unmount()
    mountForm({ returnTo: 'https://evil.example' })
    expect(link().attributes('href')).toBe('/signup')
    wrapper.unmount()
    mountForm()
    expect(link().attributes('href')).toBe('/signup')
  })
})
