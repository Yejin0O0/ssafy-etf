import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { http, ApiError } from '@/shared/api'
import { useAuthStore } from '@/features/auth'
import MyInfoPage from './MyInfoPage.vue'
let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
})
async function render() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/me', component: MyInfoPage }],
  })
  await router.push('/me')
  wrapper = mount(MyInfoPage, {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
  })
  await flushPromises()
}
it('비회원은 개인정보 없이 로그인 복귀 링크를 보여준다', async () => {
  const get = vi.spyOn(http, 'get')
  await render()
  expect(wrapper.text()).toContain('로그인이 필요해요')
  expect(wrapper.find('a[href="/login?returnTo=/me"]').exists()).toBe(true)
  expect(get).not.toHaveBeenCalled()
})
it('이메일 회원의 정보와 탈퇴 진입점을 보여준다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({
    data: { nickname: '테스트회원', loginType: 'EMAIL', email: 'test@example.com' },
  })
  await render()
  expect(wrapper.text()).toContain('test@example.com')
  expect(wrapper.text()).toContain('탈퇴 안내 확인')
})
it('카카오 회원에게 이메일 탈퇴 버튼을 보여주지 않는다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({
    data: { nickname: '테스트회원', loginType: 'KAKAO', email: null },
  })
  await render()
  expect(wrapper.text()).toContain('카카오 계정 탈퇴는 준비 중')
  expect(wrapper.text()).not.toContain('탈퇴 안내 확인')
})
it('조회 실패 시 재시도를 제공한다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
  await render()
  expect(wrapper.text()).toContain('내 정보를 불러오지 못했어요')
  expect(wrapper.text()).toContain('다시 시도')
})
it('탈퇴 성공 후 개인정보를 숨기고 완료 화면을 유지한다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({
    data: { nickname: '테스트회원', loginType: 'EMAIL', email: 'test@example.com' },
  })
  vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
  await render()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '탈퇴 안내 확인')!
    .trigger('click')
  await flushPromises()
  const input = document.querySelector('input')!
  input.value = 'secret123'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
  expect(wrapper.text()).toContain('탈퇴가 완료됐어요')
  expect(wrapper.text()).not.toContain('test@example.com')
  expect(useAuthStore().isLoggedIn).toBe(false)
})
