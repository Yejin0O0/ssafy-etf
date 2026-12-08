import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError, http } from '@/shared/api'
import WithdrawalPanel from './WithdrawalPanel.vue'
import { useAuthStore } from '../stores/useAuthStore'

let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  document.body.innerHTML = ''
  vi.restoreAllMocks()
})
async function open() {
  wrapper = mount(WithdrawalPanel, {
    attachTo: document.body,
    global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] },
  })
  await wrapper.get('button').trigger('click')
  await flushPromises()
}
async function submit() {
  const input = document.querySelector('input')!
  input.value = 'secret123'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
}
describe('WithdrawalPanel', () => {
  it('안내와 비밀번호 입력을 보여주고 취소하면 요청하지 않는다', async () => {
    const request = vi.spyOn(http, 'delete')
    await open()
    expect(document.body.textContent).toContain('글과 댓글은')
    expect(document.querySelector('button[type="submit"]')?.hasAttribute('disabled')).toBe(true)
    const cancel = [...document.querySelectorAll('button')].find((b) => b.textContent === '취소')!
    cancel.click()
    await flushPromises()
    expect(document.querySelector('[role="dialog"]')).toBeNull()
    expect(request).not.toHaveBeenCalled()
  })
  it('성공하면 현재 계정을 로그아웃하고 캐시를 비운다', async () => {
    vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
    queries.setQueryData(['private'], { nickname: '이전회원' })
    await open()
    await submit()
    expect(http.delete).toHaveBeenCalledWith('/api/v1/members/me', {
      data: { password: 'secret123' },
    })
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(queries.getQueryData(['private'])).toBeUndefined()
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
  it('비밀번호 오류는 입력 옆에 표시하고 재시도할 수 있다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(400, 'INVALID_INPUT', []))
    await open()
    await submit()
    expect(document.querySelector('[role="alert"]')?.textContent).toContain('비밀번호를 확인')
    expect(document.querySelector('input')?.value).toBe('')
    expect(useAuthStore().isLoggedIn).toBe(true)
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('처리 중 중복 제출과 창 닫기를 막는다', async () => {
    const request = vi.spyOn(http, 'delete').mockReturnValue(new Promise(() => {}))
    await open()
    await submit()
    document.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    document.querySelector('[data-scrim]')!.dispatchEvent(new Event('click', { bubbles: true }))
    await flushPromises()
    expect(request).toHaveBeenCalledTimes(1)
    expect(document.querySelector('[role="dialog"]')).not.toBeNull()
    expect(document.querySelector('input')?.disabled).toBe(true)
  })
  it('요청 중 계정이 바뀌면 새 계정과 캐시를 보존한다', async () => {
    let finish!: (value: object) => void
    vi.spyOn(http, 'delete').mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    await open()
    await submit()
    useAuthStore().setAccessToken('new-account')
    queries.setQueryData(['new-private'], 'new data')
    finish({ status: 204 })
    await flushPromises()
    expect(useAuthStore().accessToken).toBe('new-account')
    expect(queries.getQueryData(['new-private'])).toBe('new data')
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
})
