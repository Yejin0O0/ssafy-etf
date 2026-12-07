import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'

import { ApiError } from '@/shared/api'
import SignupForm from './SignupForm.vue'
import { useAuthStore } from '../stores/useAuthStore'
import * as authApi from '../api/authApi'

vi.mock('../api/authApi')

const api = vi.mocked(authApi)
let w: VueWrapper | undefined

beforeEach(() => {
  setActivePinia(createPinia())
  vi.useFakeTimers()
  api.sendEmailVerification.mockResolvedValue({ expiresInSeconds: 600, resendAfterSeconds: 60 })
  api.confirmEmailVerification.mockResolvedValue({ verificationProof: 'proof' })
  api.checkNicknameAvailability.mockResolvedValue({ available: true })
  api.signup.mockResolvedValue({ accessToken: 'access' })
})

afterEach(() => {
  w?.unmount()
  vi.useRealTimers()
  vi.clearAllMocks()
})

function mountForm() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  w = mount(SignupForm, { global: { plugins: [[VueQueryPlugin, { queryClient }]] } })
  return w
}

function button(wrapper: VueWrapper, text: string) {
  return wrapper.findAll('button').find((b) => b.text() === text)!
}

/** 이메일 인증을 마치고 나머지 칸을 모두 맞게 채운다 */
async function fillValidForm(wrapper: VueWrapper, overrides: { passwordConfirm?: string } = {}) {
  await wrapper.find('input[name="email"]').setValue('user@example.com')
  await button(wrapper, '인증 코드 받기').trigger('click')
  await flushPromises()
  await wrapper.find('input[name="code"]').setValue('123456')
  await button(wrapper, '확인').trigger('click')
  await flushPromises()
  await wrapper.find('input[name="password"]').setValue('password1!')
  await wrapper
    .find('input[name="passwordConfirm"]')
    .setValue(overrides.passwordConfirm ?? 'password1!')
  await wrapper.find('input[name="nickname"]').setValue('투자자1')
  await vi.advanceTimersByTimeAsync(400)
  await flushPromises()
  for (const checkbox of wrapper.findAll('input[type="checkbox"]')) await checkbox.setValue(true)
}

// MVP-A01 이메일 회원가입 화면
describe('SignupForm', () => {
  it('가입하면 Access 토큰을 저장해 바로 로그인 상태가 되고 signed-up을 보낸다', async () => {
    const wrapper = mountForm()
    await fillValidForm(wrapper)

    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(api.signup).toHaveBeenCalledWith({
      verificationProof: 'proof',
      password: 'password1!',
      nickname: '투자자1',
      agreedToTerms: true,
      agreedToPrivacy: true,
      agreedToAge14: true,
    })
    expect(useAuthStore().accessToken).toBe('access')
    expect(wrapper.emitted('signed-up')).toHaveLength(1)
  })

  it('비밀번호와 비밀번호 확인이 다르면 안내하고 가입 요청을 보내지 않는다', async () => {
    const wrapper = mountForm()
    await fillValidForm(wrapper, { passwordConfirm: 'password2!' })

    expect(wrapper.text()).toContain('비밀번호가 같지 않아요')
    expect(button(wrapper, '가입하기').attributes('disabled')).toBeDefined()
    await button(wrapper, '가입하기').trigger('click')
    expect(api.signup).not.toHaveBeenCalled()
  })

  it('필수 동의 하나를 풀면 가입 요청을 보내지 않는다', async () => {
    const wrapper = mountForm()
    await fillValidForm(wrapper)
    await wrapper.findAll('input[type="checkbox"]')[2]!.setValue(false)

    expect(button(wrapper, '가입하기').attributes('disabled')).toBeDefined()
  })

  it('이미 쓰는 닉네임이면 입력하는 동안 안내한다', async () => {
    api.checkNicknameAvailability.mockResolvedValue({ available: false, reason: 'DUPLICATED' })
    const wrapper = mountForm()
    await fillValidForm(wrapper)

    expect(wrapper.text()).toContain('이미 쓰는 닉네임이에요')
    expect(button(wrapper, '가입하기').attributes('disabled')).toBeDefined()
  })

  it('증표가 만료돼 410이면 다시 인증하라고 안내하고 이메일 인증 단계로 돌아간다', async () => {
    api.signup.mockRejectedValue(new ApiError(410, 'AUTH_VERIFICATION_PROOF_EXPIRED', []))
    const wrapper = mountForm()
    await fillValidForm(wrapper)

    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('이메일 인증을 다시 해 주세요')
    expect(button(wrapper, '인증 코드 받기')).toBeDefined()
    expect(button(wrapper, '가입하기').attributes('disabled')).toBeDefined()
    expect(useAuthStore().accessToken).toBeNull()
  })

  it('코드를 받은 뒤 이메일을 고치면 코드 받기부터 다시 한다', async () => {
    const wrapper = mountForm()
    await wrapper.find('input[name="email"]').setValue('typo@example.com')
    await button(wrapper, '인증 코드 받기').trigger('click')
    await flushPromises()
    expect(wrapper.find('input[name="code"]').exists()).toBe(true)

    await wrapper.find('input[name="email"]').setValue('user@example.com')

    expect(wrapper.find('input[name="code"]').exists()).toBe(false)
    expect(button(wrapper, '인증 코드 받기')).toBeDefined()
  })

  it('닉네임 확인이 실패하면 이유를 안내한다', async () => {
    api.checkNicknameAvailability.mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    const wrapper = mountForm()
    await fillValidForm(wrapper)

    expect(wrapper.text()).toContain('잠시 후 다시 시도해주세요.')
  })

  it('서버 입력 규칙에 걸리면 다시 시도하라고 하지 않고 입력을 확인하라고 안내한다', async () => {
    api.signup.mockRejectedValue(new ApiError(400, 'INVALID_INPUT', []))
    const wrapper = mountForm()
    await fillValidForm(wrapper)

    await button(wrapper, '가입하기').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('입력한 내용을 다시 확인해 주세요')
  })
})
